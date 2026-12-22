package sim.maven;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;

import sim.descriptor.AbstractClassGenerator;
import sim.descriptor.DescriptorException;
import sim.descriptor.DescriptorReader;
import sim.descriptor.TransactionDescriptor;

/**
 * Generates the abstract class of a transaction from its descriptor in {@code src/main/resources}.
 */
@Mojo(name = "generate-abstract", defaultPhase = LifecyclePhase.GENERATE_SOURCES, threadSafe = true)
public class GenerateAbstractMojo extends AbstractMojo {

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    private MavenProject project;

    @Parameter(defaultValue = "${project.basedir}/src/main/resources")
    private File resourcesDirectory;

    @Parameter(defaultValue = "${project.build.directory}/generated-sources/apx")
    private File outputDirectory;

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        Path resources = resourcesDirectory.toPath();
        List<Path> descriptors = new ArrayList<>();
        if (Files.isDirectory(resources)) {
            try (Stream<Path> files = Files.list(resources)) {
                files.filter(f -> DescriptorReader.FILE_NAME.matcher(f.getFileName().toString()).matches())
                     .forEach(descriptors::add);
            } catch (IOException e) {
                throw new MojoExecutionException("Cannot list " + resources, e);
            }
        }
        if (descriptors.size() != 1) {
            throw new MojoFailureException("A transaction needs exactly one descriptor [UUAA]T[CODE]-[VERSION]-"
                    + "[COUNTRY].xml in src/main/resources (General, pag. 91); found " + descriptors.size());
        }
        Path descriptorFile = descriptors.get(0);
        TransactionDescriptor descriptor;
        try (InputStream in = Files.newInputStream(descriptorFile)) {
            descriptor = DescriptorReader.read(in, descriptorFile.getFileName().toString());
        } catch (DescriptorException e) {
            throw new MojoFailureException(e.getMessage(), e);
        } catch (IOException e) {
            throw new MojoExecutionException("Cannot read " + descriptorFile, e);
        }

        String expectedArtifact = descriptor.transactionName() + "-" + descriptor.version() + "-"
                + descriptor.country();
        if (!expectedArtifact.equals(project.getArtifactId())) {
            throw new MojoFailureException("The artifactId must be " + expectedArtifact + " (the name of the "
                    + "transaction project, APX CLI pag. 103); it is " + project.getArtifactId());
        }

        Path target = outputDirectory.toPath().resolve(descriptor.javaPackage().replace('.', File.separatorChar))
                .resolve(descriptor.abstractClassName() + ".java");
        try {
            Files.createDirectories(target.getParent());
            Files.writeString(target, AbstractClassGenerator.generate(descriptor), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new MojoExecutionException("Cannot write " + target, e);
        }
        project.addCompileSourceRoot(outputDirectory.getAbsolutePath());
        getLog().info("Generated " + descriptor.abstractClassName() + " from " + descriptor.fileName());
    }
}
