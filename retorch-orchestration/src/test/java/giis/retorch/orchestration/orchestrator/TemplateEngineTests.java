/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.orchestrator;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * The placeholder engine shared by the scripts and the Jenkinsfile.
 */
public class TemplateEngineTests {

    private static void assertRender(String message, String expected, String template, String... keyValues) {
        Map<String, String> values = new HashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            values.put(keyValues[i], keyValues[i + 1]);
        }
        assertEquals(message, expected, TemplateEngine.render(template, values));
    }

    @Test
    public void testTokensInsideALine() {
        assertRender("every occurrence is replaced", "a-1-b-1", "a-${X}-b-${X}", "${X}", "1");
        assertRender("unknown tokens are kept", "echo ${BUILD_NUMBER} 1", "echo ${BUILD_NUMBER} ${X}", "${X}", "1");
        assertRender("the values are not scanned again", "${Y} ${X}", "${X} ${Y}", "${X}", "${Y}", "${Y}", "${X}");
        assertRender("a value with its own token", "a ${X} b", "${X}", "${X}", "a ${X} b");
        assertRender("a token nested in a shell default", "R=\"${A:-x}\"", "R=\"${A:-${B}}\"", "${B}", "x");
    }

    @Test
    public void testTokensAloneInTheirLine() {
        assertRender("every line of the value is indented", "  begin\n    one\n    two\n\n    three\n  end",
                "  begin\n    ${BLOCK}\n  end", "${BLOCK}", "one\ntwo\n\nthree");
        assertRender("also when its first line is empty", "\n    one", "    ${BLOCK}", "${BLOCK}", "\none");
        assertRender("without indentation it is verbatim", "x\n  keeps\n    its indentation\ny",
                "x\n${BLOCK}\ny", "${BLOCK}", "  keeps\n    its indentation");
        assertRender("only the empty optional lines disappear", "a\n\nb",
                "a\n  ${PROFILING_X}\n\n${OPTIONAL_Y}\nb", "${PROFILING_X}", "", "${OPTIONAL_Y}", "");
        assertRender("other empty lines stay", "a\n\nb", "a\n${CUSTOM}\nb", "${CUSTOM}", "");
    }

    @Test
    public void testLoadStripsTheHeaderAndTheLastLineBreak() {
        String loaded = TemplateEngine.load("generictemplates/Jenkinsfile.tmpl");
        assertTrue(loaded.startsWith("// Copyright"));
        String text = TemplateEngine.withoutHeader(loaded);
        assertTrue(text, text.startsWith("pipeline {\n  agent {label '${AGENT_LABEL}'}"));
        assertTrue(text, text.endsWith("} // EndPipeline"));
        assertThrows(IllegalStateException.class, () -> TemplateEngine.load("generictemplates/missing.tmpl"));
    }
}
