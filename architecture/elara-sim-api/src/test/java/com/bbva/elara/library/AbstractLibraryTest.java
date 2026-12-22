package com.bbva.elara.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.bbva.elara.domain.transaction.Context;
import com.bbva.elara.domain.transaction.ThreadContext;

class AbstractLibraryTest {

    private final AbstractLibrary library = new AbstractLibrary() { };

    @AfterEach
    void tearDown() {
        ThreadContext.remove();
    }

    @Test
    void advicesGoToTheThreadContext() {
        Context context = new Context();
        ThreadContext.set(context);
        library.addAdvice("SIMU00000001");
        library.addAdvice("SIMU00000002", 5);
        library.addAdviceWithDescription("SIMU00000003", "text");
        assertEquals(3, context.getAdviceList().size());
        assertSame(context.getAdvice(), library.getAdvice());
        assertEquals(3, library.getAdviceList().size());
    }

    @Test
    void withoutThreadContextFailsWithAClearMessage() {
        assertThrows(IllegalStateException.class, () -> library.addAdvice("X"));
    }
}
