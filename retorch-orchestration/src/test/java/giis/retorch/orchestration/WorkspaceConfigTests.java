/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import giis.retorch.orchestration.classifier.ResourceSerializer;
import giis.retorch.orchestration.config.CustomHook;
import giis.retorch.orchestration.config.RetorchConfig;
import giis.retorch.orchestration.config.RetorchPaths;
import giis.retorch.orchestration.exception.InvalidConfigurationException;
import giis.retorch.orchestration.generator.OrchestrationGenerator;
import giis.retorch.orchestration.model.Activity;
import giis.retorch.orchestration.model.ExecutionPlan;
import giis.retorch.orchestration.model.Resource;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.Properties;
import java.util.function.Consumer;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * The workspace ({@code RetorchPaths}) and the typed configuration ({@code RetorchConfig}): the generator can run in
 * any folder and a bad configuration fails with a clear message.
 */
public class WorkspaceConfigTests {

    private static final String SYSTEM = WorkspaceSupport.SYSTEM;

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void testPathsLayout() {
        RetorchPaths paths = new RetorchPaths(Paths.get("ws"));
        assertEquals(Paths.get("ws"), paths.root());
        assertEquals(Paths.get("ws", ".retorch", "configurations", "XSystemResources.json"), paths.resourcesFile("X"));
        assertEquals(Paths.get("ws", ".retorch", "scripts", "tjoblifecycles"), paths.tjobScriptsDir());
        assertEquals(Paths.get("ws", ".retorch", "customscriptscode", "custom.env"), paths.customFile(CustomHook.ENV));
        assertEquals(Paths.get("ws", ".retorch", "executionplan.json"), paths.executionPlanFile());
    }

    @Test
    public void testGeneratorRunsInAnotherFolder() throws Exception {
        Path workspace = WorkspaceSupport.newWorkspace(tmp);
        FileUtils.copyDirectory(new File(".retorch/customscriptscode"),
                workspace.resolve(".retorch/customscriptscode").toFile());
        File out = tmp.newFolder("out");

        String pipeline = WorkspaceSupport.generate(workspace, out);

        IntegrationUtils.testStringAgainstPath(OrchestrationIntegrationTests.EXPECTED_OUTPUT_PATH
                + "outputTestIntegration", pipeline);
        assertTrue(Files.exists(workspace.resolve(".retorch/scripts/tjoblifecycles/tjob-setup.sh")));
        assertTrue(Files.exists(workspace.resolve(".retorch/envfiles/tjoba.env")));
        assertTrue(new File(out, "Jenkinsfile").exists());
        assertFalse(Files.exists(workspace.resolve(".retorch/executionplan.json")));
    }

    @Test
    public void testProfilingOverrideReplacesTheProperty() throws Exception {
        Path workspace = WorkspaceSupport.newWorkspace(tmp);
        Path plan = workspace.resolve(".retorch/executionplan.json");
        Path monitor = workspace.resolve(".retorch/scripts/resourcemonitor.sh");
        OrchestrationGenerator generator = new OrchestrationGenerator(new RetorchPaths(workspace));
        WorkspaceSupport.generate(generator.withProfiling(true), tmp.newFolder());
        assertTrue(Files.exists(plan) && Files.exists(monitor));

        WorkspaceSupport.addProperties(workspace, "profiling=true");
        WorkspaceSupport.generate(generator.withProfiling(false), tmp.newFolder());
        assertFalse("the files of the previous generation are removed", Files.exists(plan) || Files.exists(monitor));
    }

    private static RetorchConfig config(String... namesAndValues) {
        Properties props = new Properties();
        for (int i = 0; i < namesAndValues.length; i += 2) {
            props.setProperty(namesAndValues[i], namesAndValues[i + 1]);
        }
        return new RetorchConfig(props, "f.properties");
    }

    @Test
    public void testAppUrlAndProfilingAreRead() {
        RetorchConfig config = config("app-url", "http://sut-$TJOB_NAME:80", "profiling", "false");
        assertEquals("http://sut-tjoba:80", config.appUrl("TJobA"));
        assertFalse(config.profiling());
        assertTrue(config.withProfiling(true).profiling());
        assertFalse("the original is not modified", config.profiling());
        assertFalse(config.withProfiling(null).profiling());
        assertEquals("The required property 'agentCIName' is missing in f.properties",
                assertThrows(IllegalStateException.class, config::agentCIName).getMessage());
    }

    @Test
    public void testInvalidConfigurationFilesListEveryProblem() throws Exception {
        RetorchPaths paths = new RetorchPaths(tmp.newFolder().toPath());
        Path file = paths.ciPropertiesFile();
        assertEquals("The configuration file " + file + " does not exist",
                assertThrows(InvalidConfigurationException.class, () -> RetorchConfig.load(paths)).getMessage());

        Files.createDirectories(paths.configurationsDir());
        Files.write(file, Arrays.asList("agentCIName=any", "sut-location=x", "sut-wait-interval=two", "sut-wait-limit=0",
                "price-providers=oracle", "browser-container-images=a;b", "browser-resource-pattern=(a"));
        InvalidConfigurationException error =
                assertThrows(InvalidConfigurationException.class, () -> RetorchConfig.load(paths));
        assertEquals(Arrays.asList(
                "The required property 'app-url' is missing",
                "The required property 'sut-wait-html' is missing",
                "The required property 'testsBasePath' is missing",
                "The property 'sut-wait-interval' must be a positive integer but is 'two' in " + file,
                "The property 'sut-wait-limit' must be a positive integer but is '0' in " + file,
                "The property 'price-providers' must be a list of id=region1,region2 separated by ';' "
                        + "(e.g. oracle=global;ibm=us-south) but has 'oracle' in " + file,
                "The property 'browser-container-images' must be a regular expression over the image names with only letters, "
                        + "digits and _ . / : | ( ) ? * + ^ [ ] { } , - but is 'a;b' in " + file,
                "The property 'browser-resource-pattern' must be a regular expression over the resource ids with only letters, "
                        + "digits and _ . / : | ( ) ? * + ^ [ ] { } , - but is '(a' in " + file), error.getProblems());
    }

    @Test
    public void testInvalidResourceDefinitionsFailTheGeneration() throws Exception {
        assertInvalidResources("someplaceholder2;heavyInElasticResource.someImage", "noplaceholder",
                "The dockerImage of resource heavyInElasticResource must be 'PLACEHOLDER;image' but is 'noplaceholder'");
        assertInvalidResources("\"heavyInElasticResource\":", "\"heavy\":",
                "The key heavy of the resources file must be the resourceID of its resource, heavyInElasticResource");

        Resource noImage = new Resource("a");
        Resource noPlaceholder = new Resource("b");
        noPlaceholder.setDockerImage(" ;image");
        Resource noName = new Resource("c");
        noName.setDockerImage("PLACEHOLDER; ");
        Resource valid = new Resource("d");
        valid.setDockerImage("PLACEHOLDER;image");
        assertEquals(Arrays.asList("The dockerImage of resource a must be 'PLACEHOLDER;image' but is 'null'",
                "The dockerImage of resource b must be 'PLACEHOLDER;image' but is ' ;image'",
                "The dockerImage of resource c must be 'PLACEHOLDER;image' but is 'PLACEHOLDER; '"),
                ResourceSerializer.dockerImageProblems(Arrays.asList(noImage, noPlaceholder, noName, valid)));
    }

    /** Replaces a text of the resources file and checks the only problem of the generation, also in the lenient mode. */
    private void assertInvalidResources(String text, String replacement, String problem) throws Exception {
        Path workspace = WorkspaceSupport.newWorkspace(tmp);
        Path json = new RetorchPaths(workspace).resourcesFile(SYSTEM);
        String resources = GenericUtils.read(json);
        assertTrue(resources, resources.contains(text));
        Files.write(json, resources.replace(text, replacement).getBytes(StandardCharsets.UTF_8));
        for (boolean lenient : new boolean[] {false, true}) {
            OrchestrationGenerator generator = new OrchestrationGenerator(new RetorchPaths(workspace)).withLenient(lenient);
            InvalidConfigurationException error = assertThrows(InvalidConfigurationException.class,
                    () -> WorkspaceSupport.generate(generator, tmp.newFolder()));
            assertEquals(Collections.singletonList(problem), error.getProblems());
        }
    }

    @Test
    public void testPriceProvidersAreParsedAndValidated() {
        assertTrue(config().priceProviders().isEmpty());
        assertTrue(config("price-providers", " ").priceProviders().isEmpty());
        assertEquals("{oracle=global, ibm=us-south,eu-de}",
                config("price-providers", "oracle=global; ibm=us-south, eu-de ;").priceProviders().toString());
        for (String bad : new String[] {"oracle", "oracle=", "=global", "ibm=us-south;rm -rf", "Ibm=eu-de",
                "ibm=eu-de$(x)", "ibm=a,,b"}) {
            assertRejected("price-providers", bad, RetorchConfig::priceProviders);
        }
    }

    private static void assertRejected(String property, String bad, Consumer<RetorchConfig> reader) {
        IllegalStateException error = assertThrows("must be rejected: " + bad, IllegalStateException.class,
                () -> reader.accept(config(property, bad)));
        assertTrue(error.getMessage(), error.getMessage().contains("'" + property + "'")
                && error.getMessage().endsWith(" in f.properties"));
    }

    @Test
    public void testBrowserPatternsAreValidatedAndHaveDefaults() {
        assertFalse(config().browserContainerImages().isPresent());
        assertFalse(config("browser-container-images", "  ").browserContainerImages().isPresent());
        String images = "selenium/(standalone-|video)|my.registry/browser-[a-z]+";
        assertEquals(images, config("browser-container-images", images).browserContainerImages().get());

        assertEquals("browser", config().browserResourcePattern().pattern());
        assertEquals("browser", config("browser-resource-pattern", "  ").browserResourcePattern().pattern());
        assertTrue("case-insensitive",
                config("browser-resource-pattern", "web|chrome").browserResourcePattern().matcher("CHROME-x").find());

        for (String bad : new String[] {"a'b", "a b", "a;rm", "$(x)", "a`b`", "a\\b", "selenium/(unclosed", "a\"b"}) {
            assertRejected("browser-container-images", bad, RetorchConfig::browserContainerImages);
            assertRejected("browser-resource-pattern", bad, RetorchConfig::browserResourcePattern);
        }
    }

    /** Generates the pipeline with profiling in a new workspace with these properties and returns its scripts folder. */
    private Path generateScripts(String... properties) throws Exception {
        Path workspace = WorkspaceSupport.newWorkspace(tmp);
        WorkspaceSupport.addProperties(workspace, "profiling=true");
        WorkspaceSupport.addProperties(workspace, properties);
        WorkspaceSupport.generate(workspace, tmp.newFolder());
        return new RetorchPaths(workspace).scriptsDir();
    }

    @Test
    public void testOptionalPropertiesOnlyChangeTheirLinesOfTheScripts() throws Exception {
        Path scripts = generateScripts("sut-wait-limit=7", "sut-wait-interval=2", "price-providers=oracle=global;ibm=us-south,eu-de",
                "browser-container-images=my/(chrome|firefox)", "browser-resource-pattern=mock|heavyin");
        Path defaults = generateScripts();
        Path empty = generateScripts("price-providers=", "browser-container-images=", "browser-resource-pattern=browser");

        String waitScript = GenericUtils.read(scripts.resolve("waitforSUT.sh"));
        assertTrue(waitScript, waitScript.contains("\nWAIT_LIMIT=7\nWAIT_INTERVAL=2\n"));

        String monitor = GenericUtils.read(defaults.resolve("resourcemonitor.sh"));
        assertEquals("an empty property is the same as no property", monitor, GenericUtils.read(empty.resolve("resourcemonitor.sh")));
        assertTrue(monitor, monitor.contains("\nBROWSER_TJOBS=''\n"));
        assertEquals(monitor.replace("\nBROWSER_IMAGES_DEFAULT=",
                "\nBROWSER_IMAGES_CONFIGURED='my/(chrome|firefox)'\nBROWSER_IMAGES_DEFAULT=")
                .replace("\nBROWSER_TJOBS=''\n", "\nBROWSER_TJOBS='tjoba tjobc tjobf tjobg'\n"),
                GenericUtils.read(scripts.resolve("resourcemonitor.sh")));

        String profile = GenericUtils.read(defaults.resolve("generateusageprofile.sh"));
        assertEquals("an empty property is the same as no property", profile,
                GenericUtils.read(empty.resolve("generateusageprofile.sh")));
        assertEquals(profile.replace("\njava -jar ",
                "\n# Extra price providers (price-providers in retorchCI.properties): their regions go to the profiling tool\n"
                        + "# Browser resources (browser-resource-pattern in retorchCI.properties)\n"
                        + "java() { command java -Dusageprofile-regions-oracle=global -Dusageprofile-regions-ibm=us-south,eu-de"
                        + " -Dusageprofile-browser-resources='mock|heavyin' \"$@\"; }\njava -jar "),
                GenericUtils.read(scripts.resolve("generateusageprofile.sh")));
    }

    @Test
    public void testCustomHooksAreInsertedInTheScriptsAndThePipeline() throws Exception {
        Path workspace = WorkspaceSupport.newWorkspace(tmp);
        RetorchPaths paths = new RetorchPaths(workspace);
        Files.createDirectories(paths.customScriptsDir());
        Files.write(paths.customFile(CustomHook.COI_TEARDOWN), "echo coverage-report".getBytes(StandardCharsets.UTF_8));
        Files.write(paths.customFile(CustomHook.USAGE_PROFILE), "echo prepare-the-jar".getBytes(StandardCharsets.UTF_8));
        // the line endings and the final line break do not matter, the indentation is the user's
        Files.write(paths.customFile(CustomHook.JENKINS_POST), "echo one\r\n  echo two\r\n".getBytes(StandardCharsets.UTF_8));

        String pipeline = WorkspaceSupport.generate(new OrchestrationGenerator(paths).withProfiling(true), tmp.newFolder());
        assertTrue(pipeline, pipeline.contains(
                "\necho one\n  echo two\n      archiveArtifacts artifacts: 'artifacts/debug/**/*.*"));
        assertTrue(GenericUtils.read(paths.coiScriptsDir().resolve("coi-teardown.sh")).contains("\necho coverage-report\n"));
        String profile = GenericUtils.read(paths.scriptsDir().resolve("generateusageprofile.sh"));
        assertTrue("the hook runs before the jar is looked for", profile.contains("\necho prepare-the-jar\n")
                && profile.indexOf("prepare-the-jar") < profile.indexOf("Downloading the profiling tool"));
    }

    @Test
    public void testAFailedGenerationPreservesTheExistingArtifacts() throws Exception {
        RetorchPaths paths = new RetorchPaths(generateScripts().getParent().getParent());
        Path script = paths.scriptsDir().resolve("generateusageprofile.sh");
        byte[] oldPlan = Files.readAllBytes(paths.executionPlanFile());
        String oldScript = GenericUtils.read(script);

        ExecutionPlan gatewayOnly = ExecutionPlan.fromActivities(Collections.singletonList(new Activity(new TJob())));
        RetorchConfig config = RetorchConfig.load(paths);
        assertThrows(IllegalArgumentException.class, () -> new OrchestrationWriter(paths).generate(gatewayOnly, config));
        WorkspaceSupport.addProperties(paths.root(), "browser-resource-pattern=a;b");
        assertThrows(InvalidConfigurationException.class,
                () -> WorkspaceSupport.generate(paths.root(), tmp.newFolder()));

        assertArrayEquals(oldPlan, Files.readAllBytes(paths.executionPlanFile()));
        assertEquals(oldScript, GenericUtils.read(script));
    }
}
