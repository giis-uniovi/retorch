/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.classifier;

import giis.retorch.orchestration.exception.EmptyInputException;
import java.io.File;
import java.io.IOException;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import org.slf4j.Logger;

/** Discovers top-level classes in a classpath package and its subpackages. */
final class ClasspathDiscovery {
	private static final String CLASS_EXTENSION = ".class";
	private final Logger log;

	ClasspathDiscovery(Logger log) {
		this.log = log;
	}

	List<Class<?>> findClasses(String packageName)
			throws EmptyInputException, IOException, URISyntaxException, ClassNotFoundException {
		ClassLoader loader = Thread.currentThread().getContextClassLoader();
		if (loader == null) {
			throw new IllegalStateException("ClassLoader could not be Loaded");
		}
		String packagePath = packageName.replace('.', '/');
		URL packageUrl = loader.getResource(packagePath);
		if (packageUrl == null) {
			String message = "Package " + packageName + " not found on classpath.";
			log.error(message);
			throw new EmptyInputException(message);
		}
		if ("jar".equals(packageUrl.getProtocol())) {
			return findClassesInJar(packageUrl, packagePath, loader);
		}
		List<Class<?>> classes = new ArrayList<>();
		addDirectoryClasses(Paths.get(packageUrl.toURI()).toFile(), packageName, loader, classes);
		return classes;
	}

	private List<Class<?>> findClassesInJar(URL packageUrl, String packagePath, ClassLoader loader)
			throws IOException, URISyntaxException, ClassNotFoundException {
		JarURLConnection connection = (JarURLConnection) packageUrl.openConnection();
		String prefix = packagePath + "/";
		List<String> classNames = new ArrayList<>();
		try (JarFile jar = new JarFile(new File(connection.getJarFileURL().toURI()))) {
			Enumeration<JarEntry> entries = jar.entries();
			while (entries.hasMoreElements()) {
				String entry = entries.nextElement().getName();
				String fileName = entry.substring(entry.lastIndexOf('/') + 1);
				if (entry.startsWith(prefix) && isTopLevelClass(fileName)) {
					classNames.add(className(entry).replace('/', '.'));
				}
			}
		}
		classNames.sort(null);
		List<Class<?>> classes = new ArrayList<>();
		for (String name : classNames) {
			classes.add(Class.forName(name, false, loader));
		}
		return classes;
	}

	private void addDirectoryClasses(File directory, String packageName, ClassLoader loader, List<Class<?>> classes)
			throws ClassNotFoundException {
		File[] files = directory.listFiles();
		if (files == null) {
			log.error("Classes of the specified package {} not found", packageName);
			return;
		}
		for (File file : files) {
			if (file.isDirectory()) {
				addDirectoryClasses(file, packageName + "." + file.getName(), loader, classes);
			} else if (isTopLevelClass(file.getName())) {
				classes.add(Class.forName(packageName + '.' + className(file.getName()), false, loader));
			}
		}
	}

	private static boolean isTopLevelClass(String fileName) {
		return fileName.endsWith(CLASS_EXTENSION) && !fileName.contains("$");
	}

	private static String className(String fileName) {
		return fileName.substring(0, fileName.length() - CLASS_EXTENSION.length());
	}
}
