/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.classifier;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import giis.retorch.orchestration.config.RetorchPaths;
import giis.retorch.orchestration.exception.InvalidSystemException;
import giis.retorch.orchestration.model.AccessMode;
import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.SystemUnderTest;
import giis.retorch.orchestration.model.TestCase;

/** Builds a system under test from RETORCH annotations and resource definitions. */
public class RetorchClassifier {
	private static final Logger log = LoggerFactory.getLogger(RetorchClassifier.class);

	private final ResourceSerializer deserializer;
	private final Map<String, Resource> loadedResources;
	private final ClasspathDiscovery discovery = new ClasspathDiscovery(log);
	private final AnnotationReader annotations = new AnnotationReader(log);
	private boolean lenient;

	public RetorchClassifier() {
		this(new ResourceSerializer(), null);
	}

	public RetorchClassifier(RetorchPaths paths) {
		this(new ResourceSerializer(paths), null);
	}

	/** Uses the caller's resource definitions, keyed by id. */
	public RetorchClassifier(Map<String, Resource> resources) {
		this(new ResourceSerializer(), resources);
	}

	private RetorchClassifier(ResourceSerializer deserializer, Map<String, Resource> resources) {
		this.deserializer = deserializer;
		this.loadedResources = resources;
	}

	/** In lenient mode, diagnostics are logged and classification continues with valid resources and access modes. */
	public RetorchClassifier lenient(boolean lenientMode) {
		this.lenient = lenientMode;
		return this;
	}

	/** Classifies the annotated methods of a classpath package and its subpackages. */
	public SystemUnderTest getSystemFromPackage(String systemName, String packageName) throws InvalidSystemException,
			IOException, ClassNotFoundException, URISyntaxException {
		ClassificationValidator validator = new ClassificationValidator(log);
		Map<String, Resource> resources = getValidatedResources(systemName, validator);
		List<Class<?>> classes = discovery.findClasses(packageName);
		SystemUnderTest system = new SystemUnderTest(systemName);
		if (!classes.isEmpty()) {
			system.addListOfResources(new ArrayList<>(resources.values()));
		}
		for (Class<?> testClass : classes) {
			addTestCases(system, testClass, getClassMethods(testClass), resources, validator);
		}
		validator.throwIfInvalid(systemName, lenient);
		return system;
	}

	/** Classifies the annotated methods declared in a single class. */
	public SystemUnderTest getSystemFromClass(String systemName, Class<?> testCaseClass) throws InvalidSystemException,
			IOException {
		ClassificationValidator validator = new ClassificationValidator(log);
		Map<String, Resource> resources = getValidatedResources(systemName, validator);
		List<Method> methods = getClassMethods(testCaseClass);
		if (methods.isEmpty()) {
			String message = "No annotated methods found in class " + testCaseClass.getName();
			log.error(message);
			throw new EmptyInputException(message);
		}
		SystemUnderTest system = new SystemUnderTest(systemName);
		system.addListOfResources(new ArrayList<>(resources.values()));
		addTestCases(system, testCaseClass, methods, resources, validator);
		validator.throwIfInvalid(systemName, lenient);
		return system;
	}

	private Map<String, Resource> getValidatedResources(String systemName, ClassificationValidator validator)
			throws IOException {
		Map<String, Resource> resources = loadedResources != null ? loadedResources : deserializer.deserializeResources(systemName);
		return validator.validateResources(resources.values());
	}

	private void addTestCases(SystemUnderTest system, Class<?> testClass, List<Method> methods,
			Map<String, Resource> resources, ClassificationValidator validator) {
		for (Method method : methods) {
			if (annotations.isAnnotated(method)) {
				TestCase test = annotations.readTestCase(method, testClass, resources, validator);
				if (validator.validateTestCase(test)) {
					system.addTestCase(test);
				}
			}
		}
	}

	/** Checks that a test case has access modes. */
	public boolean validateTestCase(TestCase testCase) {
		return new ClassificationValidator(log).validateTestCase(testCase);
	}

	/** Reads an individual method as a test case. */
	public TestCase getTestCasesFromMethod(Method currentMethod, Class<?> currentClass,
			Map<String, Resource> resourceMap) {
		return annotations.readTestCase(currentMethod, currentClass, resourceMap, new ClassificationValidator(log));
	}

	/** Reads and validates the access modes on an individual method. */
	public List<AccessMode> getAccessModesFromMethod(Method testMethod, Map<String, Resource> resourceMap) {
		return annotations.readAccessModes(testMethod, resourceMap, new ClassificationValidator(log));
	}

	/** Looks up the resource used by an access mode. */
	public Optional<Resource> getRequiredResource(String idResource, Map<String, Resource> resourceMap) {
		return new ClassificationValidator(log).getRequiredResource(idResource, resourceMap);
	}

	/** Lists declared methods in signature order, excluding synthetic and instrumentation methods. */
	public List<Method> getClassMethods(Class<?> testClass) {
		return annotations.getClassMethods(testClass);
	}
}
