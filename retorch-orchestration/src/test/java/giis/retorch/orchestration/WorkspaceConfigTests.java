/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import giis.retorch.orchestration.config.RetorchConfig;
import giis.retorch.orchestration.config.RetorchPaths;
import giis.retorch.orchestration.exception.InvalidConfigurationException;
import giis.retorch.orchestration.generator.OrchestrationGenerator;
import giis.retorch.orchestration.model.Activity;
import giis.retorch.orchestration.model.ExecutionPlan;
import giis.retorch.orchestration.model.TJob;
import giis.retorch.orchestration.orchestrator.OrchestrationWriter;
import org.apache.commons.io.FileUtils;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Collections;
import java.util.Properties;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * The workspace ({@code RetorchPaths}) and the typed configuration ({@code RetorchConfig}): the generator can run in
 * any folder and a bad configuration fails with a clear message.
 */
public class WorkspaceConfigTests {

    private static final String SYSTEM = "SyntheticIntegration";

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void testPathsLayout() {
        RetorchPaths paths = new RetorchPaths(Paths.get("ws"));
        assertEquals(Paths.get("ws", ".retorch", "configurations", "XSystemResources.json"), paths.resourcesFile("X"));
        assertEquals(Paths.get("ws", ".retorch", "scripts", "tjoblifecycles"), paths.tjobScriptsDir());
        assertEquals(Paths.get("ws", ".retorch", "customscriptscode", "custom.env"), paths.customFile(giis.retorch.orchestration.config.CustomHook.ENV));
        assertEquals(Paths.get("ws", ".retorch", "executionplan.json"), paths.executionPlanFile());
    }

    @Test
    public void testGeneratorRunsInAnotherFolder() throws Exception {
        Path workspace = tmp.newFolder("workspace").toPath();
        copyConfigurations(workspace);
        FileUtils.copyDirectory(new File(".retorch/customscriptscode"),
                workspace.resolve(".retorch/customscriptscode").toFile());
        File out = tmp.newFolder("out");

        String pipeline = new OrchestrationGenerator(new RetorchPaths(workspace))
                .generateJenkinsfile("giis.retorch.orchestration.testdata.integration", SYSTEM,
                        out.getPath() + File.separator);

        IntegrationUtils.testStringAgainstPath(OrchestrationIntegrationTests.EXPECTED_OUTPUT_PATH
                + "outputTestIntegration", pipeline);
        assertTrue(Files.exists(workspace.resolve(".retorch/scripts/tjoblifecycles/tjob-setup.sh")));
        assertTrue(Files.exists(workspace.resolve(".retorch/envfiles/tjoba.env")));
        assertTrue(new File(out, "Jenkinsfile").exists());
        assertFalse(Files.exists(workspace.resolve(".retorch/executionplan.json")));
    }

    @Test
    public void testProfilingOverrideFromTheGenerator() throws Exception {
        Path workspace = tmp.newFolder("workspace").toPath();
        copyConfigurations(workspace);
        new OrchestrationGenerator(new RetorchPaths(workspace)).withProfiling(true)
                .generateJenkinsfile("giis.retorch.orchestration.testdata.integration", SYSTEM,
                        tmp.newFolder("out").getPath() + File.separator);
        assertTrue(Files.exists(workspace.resolve(".retorch/executionplan.json")));
        assertTrue(Files.exists(workspace.resolve(".retorch/scripts/resourcemonitor.sh")));
    }

    @Test
    public void testMissingPropertyNamesTheProperty() {
        Properties props = new Properties();
        props.setProperty("agentCIName", "any");
        RetorchConfig config = new RetorchConfig(props, "somefile.properties");
        assertEquals("any", config.agentCIName());
        try {
            config.appUrl("tjoba");
            fail("app-url is required");
        } catch (IllegalStateException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("'app-url'")
                    && e.getMessage().contains("somefile.properties"));
        }
    }

    @Test
    public void testAppUrlAndProfilingOverride() {
        Properties props = new Properties();
        props.setProperty("app-url", "http://sut-$TJOB_NAME:80");
        props.setProperty("profiling", "false");
        RetorchConfig config = new RetorchConfig(props, "x");
        assertEquals("http://sut-tjoba:80", config.appUrl("TJobA"));
        assertFalse(config.profiling());
        assertTrue(config.withProfiling(true).profiling());
        assertFalse("the original is not modified", config.profiling());
        assertFalse(config.withProfiling(null).profiling());
    }

    @Test
    public void testMissingConfigurationFile() throws Exception {
        try {
            RetorchConfig.load(new RetorchPaths(tmp.newFolder("empty").toPath()));
            fail("the file does not exist");
        } catch (InvalidConfigurationException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("retorchCI.properties"));
        }
    }

    @Test
    public void testLoadListsAllTheMissingProperties() throws Exception {
        Path workspace = tmp.newFolder("incomplete").toPath();
        Files.createDirectories(workspace.resolve(".retorch/configurations"));
        Files.write(workspace.resolve(".retorch/configurations/retorchCI.properties"),
                ("agentCIName=any" + System.lineSeparator() + "sut-location=x").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        try {
            RetorchConfig.load(new RetorchPaths(workspace));
            fail("three required properties are missing");
        } catch (InvalidConfigurationException e) {
            assertEquals(3, e.getProblems().size());
            assertTrue(e.getMessage(), e.getMessage().contains("'app-url'")
                    && e.getMessage().contains("'sut-wait-html'") && e.getMessage().contains("'testsBasePath'"));
        }
    }

    @Test
    public void testInvalidDockerImageFailsTheGeneration() throws Exception {
        Path workspace = tmp.newFolder("workspace").toPath();
        copyConfigurations(workspace);
        Path json = workspace.resolve(".retorch/configurations/" + SYSTEM + "SystemResources.json");
        String content = new String(Files.readAllBytes(json), StandardCharsets.UTF_8);
        Files.write(json, content.replace("someplaceholder2;heavyInElasticResource.someImage", "noplaceholder")
                .getBytes(StandardCharsets.UTF_8));
        try {
            new OrchestrationGenerator(new RetorchPaths(workspace))
                    .generateJenkinsfile("giis.retorch.orchestration.testdata.integration", SYSTEM,
                            tmp.newFolder("out").getPath() + File.separator);
            fail("a docker image without placeholder is invalid");
        } catch (InvalidConfigurationException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("heavyInElasticResource")
                    && e.getMessage().contains("noplaceholder"));
        }
    }

    @Test
    public void testWaitForSutLimitAndIntervalAreProperties() throws Exception {
        Path workspace = tmp.newFolder("workspace").toPath();
        copyConfigurations(workspace);
        Path properties = workspace.resolve(".retorch/configurations/retorchCI.properties");
        Files.write(properties, (new String(Files.readAllBytes(properties), StandardCharsets.UTF_8)
                + System.lineSeparator() + "sut-wait-limit=7" + System.lineSeparator() + "sut-wait-interval=2")
                .getBytes(StandardCharsets.UTF_8));
        new OrchestrationGenerator(new RetorchPaths(workspace))
                .generateJenkinsfile("giis.retorch.orchestration.testdata.integration", SYSTEM,
                        tmp.newFolder("out").getPath());
        String script = new String(Files.readAllBytes(workspace.resolve(".retorch/scripts/waitforSUT.sh")),
                StandardCharsets.UTF_8);
        assertTrue(script, script.contains("WAIT_LIMIT=7") && script.contains("WAIT_INTERVAL=2"));
        String coiSetup = new String(Files.readAllBytes(workspace.resolve(".retorch/scripts/coilifecycles/coi-setup.sh")),
                StandardCharsets.UTF_8);
        assertTrue("the images are built with the env file of the first TJob", coiSetup.contains("/envfiles/tjoba.env"));
    }

    @Test
    public void testInvalidWaitPropertiesAreRejected() throws Exception {
        Path workspace = tmp.newFolder("bad").toPath();
        Files.createDirectories(workspace.resolve(".retorch/configurations"));
        Files.write(workspace.resolve(".retorch/configurations/retorchCI.properties"),
                ("agentCIName=a" + System.lineSeparator() + "sut-location=b" + System.lineSeparator() + "app-url=c"
                        + System.lineSeparator() + "sut-wait-html=d" + System.lineSeparator() + "testsBasePath=e"
                        + System.lineSeparator() + "sut-wait-limit=0").getBytes(StandardCharsets.UTF_8));
        try {
            RetorchConfig.load(new RetorchPaths(workspace));
            fail("the limit must be positive");
        } catch (InvalidConfigurationException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("sut-wait-limit"));
        }
    }
    @Test
    public void testPriceProvidersPropertyIsOptionalAndParsed() {
        assertTrue(new RetorchConfig(new Properties(), "x").priceProviders().isEmpty());
        Properties props = new Properties();
        props.setProperty("price-providers", " ");
        assertTrue(new RetorchConfig(props, "x").priceProviders().isEmpty());
        props.setProperty("price-providers", "oracle=global; ibm=us-south, eu-de ;");
        java.util.Map<String, String> providers = new RetorchConfig(props, "x").priceProviders();
        assertEquals("[oracle, ibm]", providers.keySet().toString());
        assertEquals("global", providers.get("oracle"));
        assertEquals("us-south,eu-de", providers.get("ibm"));
    }

    @Test
    public void testInvalidPriceProvidersAreRejectedByTheValidation() {
        for (String bad : new String[] {"oracle", "oracle=", "=global", "ibm=us-south;rm -rf", "Ibm=eu-de",
                "ibm=eu-de$(x)", "ibm=a,,b"}) {
            Properties props = new Properties();
            props.setProperty("price-providers", bad);
            try {
                new RetorchConfig(props, "f.properties").priceProviders();
                fail("must be rejected: " + bad);
            } catch (IllegalStateException e) {
                assertTrue(e.getMessage(), e.getMessage().contains("price-providers") && e.getMessage().contains("f.properties"));
            }
        }
    }

    @Test
    public void testBrowserContainerImagesAreValidatedAndOptional() {
        Properties props = new Properties();
        assertFalse(new RetorchConfig(props, "f").browserContainerImages().isPresent());
        props.setProperty("browser-container-images", "  ");
        assertFalse(new RetorchConfig(props, "f").browserContainerImages().isPresent());
        props.setProperty("browser-container-images", "selenium/(standalone-|video)|my.registry/browser-[a-z]+");
        assertEquals("selenium/(standalone-|video)|my.registry/browser-[a-z]+",
                new RetorchConfig(props, "f").browserContainerImages().get());
        for (String bad : new String[] {"a'b", "a b", "a;rm", "$(x)", "a`b`", "a\\b", "selenium/(unclosed", "a\"b"}) {
            props.setProperty("browser-container-images", bad);
            try {
                new RetorchConfig(props, "f.properties").browserContainerImages();
                fail("must be rejected: " + bad);
            } catch (IllegalStateException e) {
                assertTrue(e.getMessage(), e.getMessage().contains("browser-container-images")
                        && e.getMessage().contains("f.properties"));
            }
        }
    }

    @Test
    public void testBrowserResourcePatternIsValidatedAndHasADefault() {
        Properties props = new Properties();
        assertEquals("browser", new RetorchConfig(props, "f").browserResourcePattern().pattern());
        props.setProperty("browser-resource-pattern", "  ");
        assertEquals("browser", new RetorchConfig(props, "f").browserResourcePattern().pattern());
        props.setProperty("browser-resource-pattern", "web|chrome");
        assertTrue(new RetorchConfig(props, "f").browserResourcePattern().matcher("WebBrowser").find());
        assertTrue("case-insensitive", new RetorchConfig(props, "f").browserResourcePattern().matcher("CHROME-x").find());
        for (String bad : new String[] {"a'b", "a b", "a;rm", "$(x)", "(unclosed", "a\"b"}) {
            props.setProperty("browser-resource-pattern", bad);
            try {
                new RetorchConfig(props, "f.properties").browserResourcePattern();
                fail("must be rejected: " + bad);
            } catch (IllegalStateException e) {
                assertTrue(e.getMessage(), e.getMessage().contains("browser-resource-pattern")
                        && e.getMessage().contains("f.properties"));
            }
        }
    }

    @Test
    public void testTJobsWithBrowserResourcesAreListedInTheMonitorScript() throws Exception {
        String none = generatedScript("", "resourcemonitor.sh");
        assertTrue(none, none.contains("\nBROWSER_TJOBS=''\n"));
        assertEquals("the default pattern matches no resource of this system", none,
                generatedScript("browser-resource-pattern=browser", "resourcemonitor.sh"));
        String with = generatedScript("browser-resource-pattern=mock|heavyin", "resourcemonitor.sh");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?m)^BROWSER_TJOBS='([^']+)'$").matcher(with);
        assertTrue(with, m.find());
        for (String id : m.group(1).split(" ")) {
            assertTrue("TJob id as in the stages: " + id, id.matches("tjob[a-z0-9]*"));
        }
    }

    @Test
    public void testGatewayOnlyPlanPreservesExistingArtifacts() throws Exception {
        String oldScript = usageProfileScript("");
        RetorchPaths paths = new RetorchPaths(lastWorkspace);
        byte[] oldPlan = Files.readAllBytes(paths.executionPlanFile());
        ExecutionPlan gatewayOnly = ExecutionPlan.fromActivities("empty",
                Collections.singletonList(new Activity(new TJob())));
        RetorchConfig config = RetorchConfig.load(paths);
        OrchestrationWriter writer = new OrchestrationWriter(paths);

        assertThrows(IllegalArgumentException.class, () -> writer.generate(gatewayOnly, config));
        assertArrayEquals(oldPlan, Files.readAllBytes(paths.executionPlanFile()));
        assertEquals(oldScript, new String(Files.readAllBytes(paths.scriptsDir().resolve("generateusageprofile.sh")),
                StandardCharsets.UTF_8));
    }

    @Test
    public void testInvalidBrowserResourcePatternPreservesExistingScripts() throws Exception {
        String oldScript = usageProfileScript("");
        RetorchPaths paths = new RetorchPaths(lastWorkspace);
        Files.write(paths.ciPropertiesFile(), "\nbrowser-resource-pattern=a;b\n".getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.APPEND);
        try {
            new OrchestrationGenerator(paths).generateJenkinsfile(
                    "giis.retorch.orchestration.testdata.integration", SYSTEM, tmp.newFolder().getPath());
            fail("an invalid resource pattern must be rejected by the validation of the configuration");
        } catch (InvalidConfigurationException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("browser-resource-pattern"));
        }
        assertEquals(oldScript, new String(Files.readAllBytes(paths.scriptsDir().resolve("generateusageprofile.sh")),
                StandardCharsets.UTF_8));
    }

    private String generatedScript(String extraProperties, String script) throws Exception {
        usageProfileScript(extraProperties);
        return new String(Files.readAllBytes(lastWorkspace.resolve(".retorch/scripts/" + script)), StandardCharsets.UTF_8);
    }

    private Path lastWorkspace;

    @Test
    public void testBrowserContainerImagesOverrideTheScriptOnlyWhenConfigured() throws Exception {
        String without = generatedScript("", "resourcemonitor.sh");
        assertFalse(without, without.contains("BROWSER_IMAGES_CONFIGURED="));
        assertEquals(without, generatedScript("browser-container-images=", "resourcemonitor.sh"));
        String with = generatedScript("browser-container-images=my/(chrome|firefox)", "resourcemonitor.sh");
        assertTrue(with, with.contains("\nBROWSER_IMAGES_CONFIGURED='my/(chrome|firefox)'\n"));
        assertTrue("defined before it is used", with.indexOf("BROWSER_IMAGES_CONFIGURED='") < with.indexOf("BROWSER_IMAGES=\""));
        assertEquals("only that line is added", without.length() + "BROWSER_IMAGES_CONFIGURED='my/(chrome|firefox)'".length() + 1,
                with.length());
        assertTrue(generatedScript("", "coilifecycles/coi-setup.sh").contains("resourcemonitor.sh\" startbrowsers"));
        assertTrue(generatedScript("", "coilifecycles/coi-teardown.sh").contains("resourcemonitor.sh\" stopbrowsers"));
    }

    private String usageProfileScript(String extraProperties) throws Exception {
        Path workspace = tmp.newFolder().toPath();
        lastWorkspace = workspace;
        copyConfigurations(workspace);
        Path properties = workspace.resolve(".retorch/configurations/retorchCI.properties");
        Files.write(properties, (new String(Files.readAllBytes(properties), StandardCharsets.UTF_8)
                + System.lineSeparator() + "profiling=true" + System.lineSeparator() + extraProperties)
                .getBytes(StandardCharsets.UTF_8));
        new OrchestrationGenerator(new RetorchPaths(workspace))
                .generateJenkinsfile("giis.retorch.orchestration.testdata.integration", SYSTEM, tmp.newFolder().getPath());
        return new String(Files.readAllBytes(workspace.resolve(".retorch/scripts/generateusageprofile.sh")),
                StandardCharsets.UTF_8);
    }

    @Test
    public void testBrowserResourcePatternIsForwardedToTheUsageProfileScriptOnlyWhenCustomized() throws Exception {
        String without = usageProfileScript("");
        assertEquals("the default is not forwarded", without, usageProfileScript("browser-resource-pattern=browser"));
        String with = usageProfileScript("browser-resource-pattern=web|chrome");
        assertTrue(with, with.contains("java() { command java -Dusageprofile-browser-resources='web|chrome' \"$@\"; }"));
    }

    @Test
    public void testPriceProvidersAreForwardedToTheUsageProfileScriptOnlyWhenConfigured() throws Exception {
        String without = usageProfileScript("price-providers=");
        assertFalse(without, without.contains("usageprofile-regions") || without.contains("java()"));
        assertEquals("a property that is absent is the same as an empty one", without, usageProfileScript(""));

        String with = usageProfileScript("price-providers=oracle=global;ibm=us-south,eu-de");
        assertTrue(with, with.contains("java() { command java -Dusageprofile-regions-oracle=global "
                + "-Dusageprofile-regions-ibm=us-south,eu-de \"$@\"; }"));
        assertTrue("defined before the java call", with.indexOf("java() {") < with.indexOf("java -jar"));
        int start = with.indexOf("# Extra price providers");
        int end = with.indexOf("java -jar");
        assertEquals("only that block is added", without, with.substring(0, start) + with.substring(end));
    }

    @Test
    public void testCustomJenkinsPostStepsIgnoreTheFinalLineBreakAndTheLineEndings() throws Exception {
        String expected = pipelineWithPostSteps("echo one\necho two\n");
        assertTrue(expected, expected.contains("echo one\necho two\n"));
        assertEquals(expected, pipelineWithPostSteps("echo one\necho two"));
        assertEquals(expected, pipelineWithPostSteps("echo one\r\necho two\r\n"));
    }

    private String pipelineWithPostSteps(String steps) throws Exception {
        Path workspace = tmp.newFolder().toPath();
        copyConfigurations(workspace);
        Path hook = new RetorchPaths(workspace).customFile(giis.retorch.orchestration.config.CustomHook.JENKINS_POST);
        Files.createDirectories(hook.getParent());
        Files.write(hook, steps.getBytes(StandardCharsets.UTF_8));
        return new OrchestrationGenerator(new RetorchPaths(workspace)).generateJenkinsfile(
                "giis.retorch.orchestration.testdata.integration", SYSTEM, tmp.newFolder().getPath());
    }

    private static void copyConfigurations(Path workspace) throws Exception {
        FileUtils.copyDirectory(new File(".retorch/configurations"),
                workspace.resolve(".retorch/configurations").toFile());
    }
}
