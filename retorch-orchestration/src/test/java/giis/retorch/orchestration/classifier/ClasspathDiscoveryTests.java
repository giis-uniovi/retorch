/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.classifier;

import giis.retorch.orchestration.exception.EmptyInputException;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Collectors;

import static java.util.Arrays.asList;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/** Classes of a package found with the context class loader, in folders and inside a jar. */
public class ClasspathDiscoveryTests {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();
    private final ClasspathDiscovery discovery = new ClasspathDiscovery(LoggerFactory.getLogger(getClass()));
    private ClassLoader original;

    @Before
    public void setUp() {
        original = Thread.currentThread().getContextClassLoader();
    }

    @After
    public void tearDown() {
        Thread.currentThread().setContextClassLoader(original);
    }

    @Test
    public void testClassesInsideAJarAreFoundInOrder() throws Exception {
        String folder = "giis/retorch/orchestration/testdata/synteticpackage/";
        File jar = tmp.newFile("tests.jar");
        try (JarOutputStream out = new JarOutputStream(new FileOutputStream(jar))) {
            // neither sorted nor only the classes of the package
            for (String entry : asList("Other.class", folder, folder + "insidepackage/",
                    folder + "insidepackage/SyntheticClassOneTests.class", folder + "SyntheticClassTwoTests.class",
                    folder + "SyntheticClassTwoTests$Inner.class", folder + "notes.txt",
                    "giis/retorch/orchestration/ClassifierTests.class")) {
                out.putNextEntry(new JarEntry(entry));
                copyClass(entry, out);
                out.closeEntry();
            }
        }
        // no parent, so the classes can only come from the jar
        try (URLClassLoader jarLoader = new URLClassLoader(new URL[] {jar.toURI().toURL()}, null)) {
            Thread.currentThread().setContextClassLoader(jarLoader);
            List<Class<?>> classes = discovery.findClasses("giis.retorch.orchestration.testdata.synteticpackage");
            assertEquals(asList("SyntheticClassTwoTests", "SyntheticClassOneTests"),
                    classes.stream().map(Class::getSimpleName).collect(Collectors.toList()));
            assertSame(jarLoader, classes.get(0).getClassLoader());
        }
    }

    private void copyClass(String entry, JarOutputStream out) throws Exception {
        try (InputStream in = entry.endsWith(".class") ? original.getResourceAsStream(entry) : null) {
            for (int read = in == null ? -1 : in.read(); read >= 0; read = in.read()) {
                out.write(read);
            }
        }
    }

    @Test
    public void testPlacesWithoutClasses() throws Exception {
        assertThrows(EmptyInputException.class, () -> discovery.findClasses("package.that.doesnotexist"));

        tmp.newFile("file");
        try (URLClassLoader loader = new URLClassLoader(new URL[] {tmp.getRoot().toURI().toURL()}, null)) {
            Thread.currentThread().setContextClassLoader(loader);
            assertTrue("a file is not a package", discovery.findClasses("file").isEmpty());
        }
        Thread.currentThread().setContextClassLoader(null);
        assertThrows(IllegalStateException.class, () -> discovery.findClasses("file"));
    }
}
