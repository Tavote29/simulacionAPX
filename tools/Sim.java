import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Lanzador del simulador APX. Se ejecuta sin compilar ({@code java tools/Sim.java ...}) y solo usa el JDK,
 * para que funcione igual en Windows, macOS y Linux. Los envoltorios {@code sim} y {@code sim.cmd} lo llaman.
 *
 * <p>Los mensajes van sin acentos a proposito: en Windows con JDK 17 la consola puede no mostrarlos bien.</p>
 */
public class Sim {

    static final String BASE_URL = "http://localhost:8101/APX_Runtime_Online";
    static final String CONSOLE_USER = "admin";
    static final String CONSOLE_PASSWORD = "admin";
    static final int PORT = 8101;
    static final Duration DEPLOY_TIMEOUT = Duration.ofSeconds(40);

    static final Path ROOT = Path.of("").toAbsolutePath();
    static final Path ARCH = ROOT.resolve("architecture");
    static final Path UD = ROOT.resolve("uuaa-simu");
    static final Path DIST = ARCH.resolve("runtime-dist/target/felix");
    static final Path FELIX = ROOT.resolve("runtime/felix");
    static final Path DEPLOY = FELIX.resolve("deploy");
    static final Path ROLLBACK = FELIX.resolve("rollback");
    static final Path TMP = FELIX.resolve("tmp");
    static final Path LOGS = FELIX.resolve("logs");

    static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");

    /** Como se escribe el comando en esta maquina. En Windows, .\sim.cmd sirve en PowerShell y en cmd (PowerShell no
     *  ejecuta lo que esta en la carpeta actual sin .\ delante). */
    static final String SIM = WINDOWS ? ".\\sim.cmd" : "./sim";

    /** Tamano del log al empezar un despliegue: la cola que se muestra empieza ahi. */
    static long logOffset = 0L;

    static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

    public static void main(String[] args) throws Exception {
        if (!Files.exists(ROOT.resolve("pom.xml")) || !Files.isDirectory(ARCH)) {
            fail("Ejecuta el lanzador desde la raiz del repositorio simulador-apx (en Windows, .\\sim.cmd; en macOS y Linux, ./sim).");
        }
        if (Runtime.version().feature() < 17) {
            fail("Se necesita Java 17 o superior. Version actual: " + Runtime.version());
        }
        String command = args.length == 0 ? "help" : args[0];
        List<String> rest = List.of(args).subList(Math.min(1, args.length), args.length);
        switch (command) {
            case "start" -> start(rest);
            case "status" -> status();
            case "deploy" -> deploy(rest);
            case "rollback" -> rollback(rest);
            case "help", "-h", "--help" -> help();
            default -> fail("Comando desconocido: " + command + ". Usa: " + SIM + " help");
        }
    }

    // ------------------------------------------------------------------ help

    static void help() {
        System.out.println("""
                Simulador APX - lanzador
                En Windows escribe .\\sim.cmd donde dice sim; en macOS y Linux, ./sim.

                  sim start [--rebuild]       Arma el runtime Felix (puerto 8101) y lo deja corriendo en esta
                                              terminal. Ctrl+C para detenerlo. --rebuild recompila la arquitectura.
                  sim status                  Estado de los bundles de la arquitectura y de la UUAA.
                  sim deploy                  Pipeline de toda la unidad de despliegue (uuaa-simu):
                                              build + pruebas + coverage + reglas. Si algo falla, NO despliega.
                  sim deploy --module X       Igual, pero solo el modulo X (p. ej. SIMUR001IMPL o elara-sim-runtime).
                  sim rollback --module X     Vuelve a la version anterior de X (repetirlo deshace el rollback).

                Consola web de Felix: %s/system/console/bundles  (usuario y clave: admin)
                """.formatted(BASE_URL));
    }

    // ----------------------------------------------------------------- start

    static void start(List<String> options) throws Exception {
        if (portInUse()) {
            fail("El puerto " + PORT + " ya esta ocupado. Si ya hay un runtime corriendo, usalo o detenlo con Ctrl+C "
                    + "en su terminal.");
        }
        boolean rebuild = options.contains("--rebuild");
        List<Module> archModules = architectureBundles();
        boolean missing = !Files.exists(DIST.resolve("felix.jar"))
                || archModules.stream().anyMatch(m -> !Files.exists(m.jar()));
        if (rebuild || missing) {
            info("Compilando la arquitectura (primera vez o --rebuild)...");
            if (maven(ARCH.resolve("pom.xml"), rebuild ? List.of("clean", "install") : List.of("install")) != 0) {
                fail("No compilo la arquitectura. Revisa la salida de Maven de arriba.");
            }
        }

        syncRuntime();
        for (Module module : archModules) {
            Path target = DEPLOY.resolve(module.jarName());
            if (rebuild || !Files.exists(target)) {
                copyAtomically(module.jar(), target);
            }
        }

        Files.createDirectories(LOGS);
        Path logFile = LOGS.resolve("felix.log");
        List<String> command = new ArrayList<>(List.of(javaExecutable(),
                "-Dfelix.config.properties=" + FELIX.resolve("conf/config.properties").toUri(),
                "-Djava.util.logging.config.file=conf/logging.properties",
                "-Dorg.slf4j.simpleLogger.showDateTime=true",
                "-Dorg.slf4j.simpleLogger.dateTimeFormat=HH:mm:ss.SSS",
                "-Dsimu.home=" + ROOT,
                "-jar", "felix.jar"));
        info("Arrancando Felix en el puerto " + PORT + " (log: " + ROOT.relativize(logFile) + ")");
        Process felix = new ProcessBuilder(command).directory(FELIX.toFile()).redirectErrorStream(true).start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (felix.isAlive()) {
                felix.destroy();
            }
        }));

        try (OutputStream log = Files.newOutputStream(logFile,
                java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND)) {
            String header = "\n===== sim start " + LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    + " =====\n";
            log.write(header.getBytes(StandardCharsets.UTF_8));
            Thread tee = new Thread(() -> tee(felix.getInputStream(), System.out, log), "felix-output");
            tee.setDaemon(true);
            tee.start();
            Thread ready = new Thread(Sim::announceWhenReady, "ready-check");
            ready.setDaemon(true);
            ready.start();
            int exit = felix.waitFor();
            tee.join(2000);
            info("Felix termino (codigo " + exit + ").");
        }
    }

    static void announceWhenReady() {
        long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        while (System.nanoTime() < deadline) {
            if (httpGet(BASE_URL + "/system/status").status() == 200) {
                info("Runtime listo.");
                info("  Estado:        " + BASE_URL + "/system/status");
                info("  Consola Felix: " + BASE_URL + "/system/console/bundles  (admin/admin)");
                info("  En otra terminal: " + SIM + " status | " + SIM + " deploy [--module X] | " + SIM + " rollback --module X");
                return;
            }
            sleep(500);
        }
        warn("El runtime no respondio en 60 s. Revisa runtime/felix/logs/felix.log");
    }

    static void tee(InputStream in, PrintStream console, OutputStream log) {
        byte[] buffer = new byte[8192];
        try {
            int read;
            while ((read = in.read(buffer)) != -1) {
                console.write(buffer, 0, read);
                console.flush();
                synchronized (log) {
                    log.write(buffer, 0, read);
                    log.flush();
                }
            }
        } catch (IOException ignored) {
            // El proceso termino; no hay nada mas que copiar.
        }
    }

    /** Copia felix.jar, core/, bundle/ y conf/ desde la distribucion; deploy/ y rollback/ no se tocan. */
    static void syncRuntime() throws IOException {
        Files.createDirectories(FELIX);
        Files.copy(DIST.resolve("felix.jar"), FELIX.resolve("felix.jar"), StandardCopyOption.REPLACE_EXISTING);
        for (String dir : List.of("core", "bundle", "conf")) {
            deleteRecursively(FELIX.resolve(dir));
            copyRecursively(DIST.resolve(dir), FELIX.resolve(dir));
        }
        for (Path dir : List.of(DEPLOY, ROLLBACK, TMP, LOGS)) {
            Files.createDirectories(dir);
        }
    }

    // ---------------------------------------------------------------- status

    static void status() {
        List<BundleState> bundles = consoleBundles();
        if (bundles == null) {
            fail("El runtime no responde en " + BASE_URL + ". Arrancalo con: " + SIM + " start");
        }
        HttpResult runtime = httpGet(BASE_URL + "/system/status");
        String label = runtime.status() == 200 ? jsonString(runtime.body(), "runtime") : "(elara-sim-runtime no responde)";
        System.out.println("Runtime: " + label);
        System.out.println();
        System.out.printf("%-4s %-32s %-14s %s%n", "ID", "BUNDLE", "VERSION", "ESTADO");
        int others = 0;
        for (BundleState b : bundles) {
            if (isOurs(b.symbolicName())) {
                System.out.printf("%-4d %-32s %-14s %s%n", b.id(), b.symbolicName(), b.version(), b.state());
            } else {
                others++;
            }
        }
        System.out.println();
        long notActive = bundles.stream().filter(b -> !isOurs(b.symbolicName()))
                .filter(b -> !"Active".equals(b.state()) && !"Fragment".equals(b.state())).count();
        System.out.println(others + " bundles de infraestructura (Felix, Jetty, consola...), "
                + (notActive == 0 ? "todos activos." : notActive + " NO activos: revisa la consola web."));
    }

    static boolean isOurs(String symbolicName) {
        return symbolicName != null && (symbolicName.startsWith("elara-sim") || symbolicName.startsWith("SIMU"));
    }

    // ---------------------------------------------------------------- deploy

    static void deploy(List<String> options) throws Exception {
        String moduleName = optionValue(options, "--module");
        if (consoleBundles() == null) {
            fail("El runtime no responde. Arrancalo primero (en otra terminal): " + SIM + " start");
        }

        List<Module> modules;
        int exit;
        if (moduleName == null) {
            modules = udModules();
            if (modules.isEmpty()) {
                fail("Todavia no hay unidad de despliegue (uuaa-simu). Usa: " + SIM + " deploy --module <modulo>");
            }
            checkParentPomHasNoDependencies();
            info("Pipeline de la unidad de despliegue uuaa-simu: " + names(modules));
            exit = maven(UD.resolve("pom.xml"), List.of("verify"));
        } else {
            Module module = findModule(moduleName);
            modules = List.of(module);
            if (module.inUd()) {
                checkParentPomHasNoDependencies();
                info("Pipeline de " + module.name() + " (y de los modulos de los que depende)");
                exit = maven(UD.resolve("pom.xml"), List.of("verify", "-pl", module.name(), "-am"));
            } else {
                info("Pipeline de " + module.name() + " (arquitectura)");
                exit = maven(ARCH.resolve("pom.xml"), List.of("install", "-pl", module.name(), "-am"));
            }
        }
        if (exit != 0) {
            System.out.println();
            fail("EL PIPELINE FALLO: no se despliega nada (como en el banco: si falla el build, una prueba,"
                    + " el coverage o una regla de calidad, el pipeline corta antes del despliegue).");
        }

        markLog();
        Map<Module, Long> previousStamps = new LinkedHashMap<>();
        for (Module module : modules) {
            Path deployed = DEPLOY.resolve(module.jarName());
            if (Files.exists(deployed)) {
                Files.copy(deployed, ROLLBACK.resolve(module.jarName()), StandardCopyOption.REPLACE_EXISTING);
            }
            previousStamps.put(module, bundleLastModified(module.name()));
            copyAtomically(module.jar(), deployed);
            info("Copiado " + module.jarName() + " a runtime/felix/deploy (la version anterior queda en rollback/)");
        }
        boolean ok = true;
        for (Module module : modules) {
            ok &= waitUntilActive(module.name(), previousStamps.get(module));
        }
        if (!ok) {
            fail("Algun componente no quedo listo. Revisa runtime/felix/logs/felix.log o vuelve atras con:"
                    + " " + SIM + " rollback --module <modulo>");
        }
        info("Despliegue terminado sin reiniciar el runtime.");
    }

    static void rollback(List<String> options) throws Exception {
        String moduleName = optionValue(options, "--module");
        if (moduleName == null) {
            fail("Indica el modulo: " + SIM + " rollback --module <modulo>");
        }
        Module module = findModule(moduleName);
        Path previous = ROLLBACK.resolve(module.jarName());
        Path current = DEPLOY.resolve(module.jarName());
        if (!Files.exists(previous)) {
            fail("No hay version anterior de " + module.name() + " en runtime/felix/rollback.");
        }
        if (consoleBundles() == null) {
            fail("El runtime no responde. Arrancalo primero (en otra terminal): " + SIM + " start");
        }
        Files.createDirectories(TMP);
        Path swap = TMP.resolve(module.jarName() + ".swap");
        if (Files.exists(current)) {
            Files.copy(current, swap, StandardCopyOption.REPLACE_EXISTING);
        }
        long previousStamp = bundleLastModified(module.name());
        markLog();
        copyAtomically(previous, current);
        if (Files.exists(swap)) {
            Files.move(swap, previous, StandardCopyOption.REPLACE_EXISTING);
        }
        info("Rollback de " + module.name() + ": se restauro la version anterior (la que estaba queda en rollback/).");
        if (!waitUntilActive(module.name(), previousStamp)) {
            fail(module.name() + " no quedo activo tras el rollback. Revisa runtime/felix/logs/felix.log");
        }
        info("Rollback terminado sin reiniciar el runtime.");
    }

    /**
     * Espera a que FileInstall instale o actualice el bundle y quede ACTIVE. La prueba de que ya se actualizo es
     * que su fecha de ultima modificacion (FileInstall la renueva en cada update) sea posterior a la que tenia
     * antes de copiar el jar ({@code previousStamp}; -1 si el bundle no existia).
     */
    static boolean waitUntilActive(String symbolicName, long previousStamp) {
        long deadline = System.nanoTime() + DEPLOY_TIMEOUT.toNanos();
        String lastState = "?";
        while (System.nanoTime() < deadline) {
            sleep(500);
            List<BundleState> bundles = consoleBundles();
            if (bundles == null) {
                continue;
            }
            BundleState bundle = findBundle(bundles, symbolicName);
            if (bundle == null) {
                continue;
            }
            lastState = bundle.state();
            long lastModified = bundleLastModified(symbolicName);
            if (lastModified > previousStamp && "Active".equals(bundle.state())) {
                return reportComponent(symbolicName, bundle);
            }
        }
        warn("  " + symbolicName + " no quedo activo en " + DEPLOY_TIMEOUT.toSeconds() + " s (ultimo estado: "
                + lastState + ").");
        printLogTail(symbolicName);
        return false;
    }

    /**
     * El bundle ya esta ACTIVE; ahora se espera a que la arquitectura lo procese: el contexto Spring de una
     * libreria (springContexts) o el registro de una transaccion (transactions) en /system/status.
     */
    static boolean reportComponent(String symbolicName, BundleState bundle) {
        long deadline = System.nanoTime() + Duration.ofSeconds(8).toNanos();
        Pattern entry = Pattern.compile("\"" + Pattern.quote(symbolicName)
                + "\":\\{\"state\":\"(\\w+)\"(?:,\"error\":\"((?:[^\"\\\\]|\\\\.)*)\")?");
        String found = null;
        String error = null;
        while (System.nanoTime() < deadline) {
            HttpResult status = httpGet(BASE_URL + "/system/status");
            if (status.status() == 200) {
                Matcher matcher = entry.matcher(status.body());
                if (matcher.find()) {
                    found = matcher.group(1);
                    error = matcher.group(2);
                    break;
                }
            }
            if (!isLibraryOrTransaction(symbolicName)) {
                break;
            }
            sleep(300);
        }
        if ("FAILED".equals(found)) {
            warn("  " + symbolicName + " " + bundle.version() + " esta ACTIVE pero la arquitectura lo rechazo:");
            warn("    " + (error == null ? "(sin detalle)" : error.replace("\\\"", "\"")));
            printLogTail(symbolicName);
            return false;
        }
        String detail = found == null ? "" : " - " + ("STARTED".equals(found) ? "contexto Spring iniciado"
                : "REGISTERED".equals(found) ? "transaccion registrada" : found);
        info("  " + symbolicName + " " + bundle.version() + " ACTIVO (bundle " + bundle.id() + ")" + detail);
        return true;
    }

    /** Librerias de implementacion (UUAARnnnIMPL) y transacciones (UUAATnnn-VV-CC). */
    static boolean isLibraryOrTransaction(String symbolicName) {
        return symbolicName.matches("[A-Z0-9]{4}R\\d{3}IMPL") || symbolicName.matches("[A-Z0-9]{4}T\\d{3}-\\d{2}-[A-Z]{2}");
    }

    static void markLog() {
        try {
            Path log = LOGS.resolve("felix.log");
            logOffset = Files.exists(log) ? Files.size(log) : 0L;
        } catch (IOException e) {
            logOffset = 0L;
        }
    }

    /** Lineas del log escritas desde markLog() que mencionan el bundle o un error. */
    static void printLogTail(String symbolicName) {
        Path log = LOGS.resolve("felix.log");
        if (!Files.exists(log)) {
            return;
        }
        try (java.io.RandomAccessFile file = new java.io.RandomAccessFile(log.toFile(), "r")) {
            long start = Math.min(logOffset, file.length());
            byte[] bytes = new byte[(int) Math.min(file.length() - start, 2_000_000L)];
            file.seek(start);
            file.readFully(bytes);
            List<String> relevant = new String(bytes, StandardCharsets.UTF_8).lines()
                    .filter(l -> l.contains(symbolicName) || l.contains("ERROR") || l.startsWith("Caused by"))
                    .toList();
            List<String> tail = relevant.subList(Math.max(0, relevant.size() - 8), relevant.size());
            if (!tail.isEmpty()) {
                warn("  Lineas relevantes del log de este despliegue:");
                tail.forEach(l -> warn("    " + (l.length() > 300 ? l.substring(0, 300) + "..." : l)));
            }
        } catch (IOException e) {
            warn("  No se pudo leer el log: " + e.getMessage());
        }
    }

    // --------------------------------------------------------------- modules

    record Module(String name, Path dir, boolean inUd) {
        String jarName() {
            return name + ".jar";
        }

        Path jar() {
            return dir.resolve("target").resolve(jarName());
        }
    }

    static List<Module> architectureBundles() throws IOException {
        List<Module> result = new ArrayList<>();
        for (String name : pomModules(ARCH.resolve("pom.xml"))) {
            Path pom = ARCH.resolve(name).resolve("pom.xml");
            if (Files.exists(pom) && "bundle".equals(pomPackaging(pom))) {
                result.add(new Module(name, ARCH.resolve(name), false));
            }
        }
        return result;
    }

    static List<Module> udModules() throws IOException {
        List<Module> result = new ArrayList<>();
        if (!Files.exists(UD.resolve("pom.xml"))) {
            return result;
        }
        for (String name : pomModules(UD.resolve("pom.xml"))) {
            Path pom = UD.resolve(name).resolve("pom.xml");
            if (Files.exists(pom) && "bundle".equals(pomPackaging(pom))) {
                result.add(new Module(name, UD.resolve(name), true));
            }
        }
        return result;
    }

    static Module findModule(String name) throws IOException {
        List<Module> all = new ArrayList<>(udModules());
        all.addAll(architectureBundles());
        for (Module module : all) {
            if (module.name().equalsIgnoreCase(name)) {
                return module;
            }
        }
        fail("No existe el modulo " + name + ". Modulos desplegables: " + names(all));
        return null;
    }

    static String names(List<Module> modules) {
        return String.join(", ", modules.stream().map(Module::name).toList());
    }

    // ------------------------------------------------------------ pom checks

    /** Patrones y antipatrones, pag. 24: el pom padre no debe declarar dependencias. */
    static void checkParentPomHasNoDependencies() throws Exception {
        Document doc = parseXml(UD.resolve("pom.xml"));
        for (Element child : children(doc.getDocumentElement())) {
            if ("dependencies".equals(child.getTagName()) && !children(child).isEmpty()) {
                fail("REGLA APX: el pom padre de la unidad de despliegue (uuaa-simu/pom.xml) declara dependencias."
                        + " Deben declararse en el pom del componente que las usa"
                        + " (Patrones y antipatrones, pag. 24). No se despliega.");
            }
        }
    }

    static List<String> pomModules(Path pom) throws IOException {
        List<String> modules = new ArrayList<>();
        Document doc = parseXml(pom);
        for (Element child : children(doc.getDocumentElement())) {
            if ("modules".equals(child.getTagName())) {
                for (Element module : children(child)) {
                    modules.add(module.getTextContent().trim());
                }
            }
        }
        return modules;
    }

    static String pomPackaging(Path pom) throws IOException {
        for (Element child : children(parseXml(pom).getDocumentElement())) {
            if ("packaging".equals(child.getTagName())) {
                return child.getTextContent().trim();
            }
        }
        return "jar";
    }

    static Document parseXml(Path file) throws IOException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            return factory.newDocumentBuilder().parse(file.toFile());
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("No se pudo leer " + file + ": " + e.getMessage(), e);
        }
    }

    static List<Element> children(Element parent) {
        List<Element> result = new ArrayList<>();
        NodeList nodes = parent.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i).getNodeType() == Node.ELEMENT_NODE) {
                result.add((Element) nodes.item(i));
            }
        }
        return result;
    }

    // ----------------------------------------------------------------- maven

    static int maven(Path pom, List<String> goals) throws IOException, InterruptedException {
        // Rutas RELATIVAS a la raiz del repo (que es el directorio de trabajo): sin espacios ni comillas. En Windows,
        // "cmd /c" con varias rutas entre comillas (p. ej. C:\Users\Juan Perez\...) recorta las comillas y falla.
        String relativePom = ROOT.relativize(pom.toAbsolutePath()).toString();
        List<String> command = new ArrayList<>();
        if (WINDOWS) {
            command.addAll(List.of("cmd", "/c", "mvnw.cmd"));
        } else {
            command.add("./mvnw");
        }
        command.addAll(List.of("-B", "-ntp", "-f", relativePom));
        command.addAll(goals);
        info("> mvnw " + String.join(" ", goals));
        Process process = new ProcessBuilder(command).directory(ROOT.toFile()).inheritIO().start();
        return process.waitFor();
    }

    static String javaExecutable() {
        Path bin = Path.of(System.getProperty("java.home"), "bin", WINDOWS ? "java.exe" : "java");
        return Files.exists(bin) ? bin.toString() : "java";
    }

    // ------------------------------------------------------------------ http

    record HttpResult(int status, String body) {
    }

    record BundleState(long id, String symbolicName, String version, String state) {
    }

    static HttpResult httpGet(String url) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(5))
                    .header("Authorization", "Basic " + Base64.getEncoder().encodeToString(
                            (CONSOLE_USER + ":" + CONSOLE_PASSWORD).getBytes(StandardCharsets.UTF_8)))
                    .GET().build();
            HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            return new HttpResult(response.statusCode(), response.body());
        } catch (ConnectException e) {
            return new HttpResult(-1, "");
        } catch (IOException e) {
            return new HttpResult(-1, e.getMessage() == null ? "" : e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new HttpResult(-1, "");
        }
    }

    static final Pattern BUNDLE_ENTRY = Pattern.compile("\\{\"id\":(\\d+),[^{}]*?\\}");

    /** Lista de bundles segun la consola web de Felix, o null si el runtime no responde. */
    static List<BundleState> consoleBundles() {
        HttpResult result = httpGet(BASE_URL + "/system/console/bundles.json");
        if (result.status() != 200) {
            return null;
        }
        List<BundleState> bundles = new ArrayList<>();
        Matcher matcher = BUNDLE_ENTRY.matcher(result.body());
        while (matcher.find()) {
            String entry = matcher.group();
            bundles.add(new BundleState(Long.parseLong(matcher.group(1)), jsonString(entry, "symbolicName"),
                    jsonString(entry, "version"), jsonString(entry, "state")));
        }
        return bundles;
    }

    static BundleState findBundle(List<BundleState> bundles, String symbolicName) {
        for (BundleState bundle : bundles) {
            if (symbolicName.equals(bundle.symbolicName())) {
                return bundle;
            }
        }
        return null;
    }

    /**
     * Fecha de ultima modificacion (ms) del bundle segun /system/status de elara-sim-runtime; -1 si el bundle no
     * existe o el endpoint no responde (p. ej. mientras se actualiza el propio elara-sim-runtime).
     */
    static long bundleLastModified(String symbolicName) {
        HttpResult result = httpGet(BASE_URL + "/system/status");
        if (result.status() != 200) {
            return -1L;
        }
        Matcher matcher = Pattern.compile("\\{\"id\":\\d+,\"symbolicName\":\"" + Pattern.quote(symbolicName)
                + "\",[^{}]*?\"lastModified\":(\\d+)\\}").matcher(result.body());
        return matcher.find() ? Long.parseLong(matcher.group(1)) : -1L;
    }

    static String jsonString(String json, String key) {
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(key) + "\":\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(json);
        return matcher.find() ? matcher.group(1).replace("\\\"", "\"").replace("\\\\", "\\") : null;
    }

    static boolean portInUse() {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("localhost", PORT), 300);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    // ----------------------------------------------------------------- files

    /**
     * Copia a tmp/ y luego mueve: FileInstall nunca ve un jar a medio escribir. En Windows un jar puede estar
     * bloqueado un instante mientras FileInstall lo lee; por eso el reemplazo se reintenta unas veces.
     */
    static void copyAtomically(Path source, Path target) throws IOException {
        Files.createDirectories(TMP);
        Files.createDirectories(target.getParent());
        Path temp = TMP.resolve(target.getFileName() + ".part");
        Files.copy(source, temp, StandardCopyOption.REPLACE_EXISTING);
        for (int attempt = 1; ; attempt++) {
            try {
                try {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                }
                return;
            } catch (java.nio.file.FileSystemException e) {
                if (attempt >= 10) {
                    throw new IOException("No se pudo reemplazar " + target + " (archivo bloqueado?): " + e.getMessage(), e);
                }
                sleep(300);
            }
        }
    }

    static void copyRecursively(Path source, Path target) throws IOException {
        try (Stream<Path> paths = Files.walk(source)) {
            for (Path path : (Iterable<Path>) paths::iterator) {
                Path destination = target.resolve(source.relativize(path).toString());
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination);
                } else {
                    Files.copy(path, destination, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    static void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(dir)) {
            List<Path> all = paths.sorted((a, b) -> b.getNameCount() - a.getNameCount()).toList();
            for (Path path : all) {
                Files.deleteIfExists(path);
            }
        }
    }

    // ----------------------------------------------------------------- utils

    static String optionValue(List<String> options, String name) {
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i).equals(name) && i + 1 < options.size()) {
                return options.get(i + 1);
            }
            if (options.get(i).startsWith(name + "=")) {
                return options.get(i).substring(name.length() + 1);
            }
        }
        return null;
    }

    static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static void info(String message) {
        System.out.println("[sim] " + message);
    }

    static void warn(String message) {
        System.out.println("[sim] AVISO " + message);
    }

    static void fail(String message) {
        System.out.println("[sim] ERROR " + message);
        System.exit(1);
    }
}
