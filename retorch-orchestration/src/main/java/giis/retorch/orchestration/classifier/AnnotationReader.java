/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.classifier;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.slf4j.Logger;

import giis.retorch.annotations.AccessModes;
import giis.retorch.orchestration.model.AccessMode;
import giis.retorch.orchestration.model.AccessModeTypes;
import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.TestCase;

/** Reads the RETORCH annotations on declared methods and builds the test cases. */
final class AnnotationReader {
	private static final String JACOCO_INIT_METHOD = "$jacocoInit";
	private final Logger log;

	AnnotationReader(Logger log) {
		this.log = log;
	}

	List<Method> getClassMethods(Class<?> testClass) {
		List<Method> methods = Arrays.stream(testClass.getDeclaredMethods())
				.filter(method -> !method.isSynthetic() && !JACOCO_INIT_METHOD.equals(method.getName()))
				.sorted(Comparator.comparing(Method::toString))
				.collect(Collectors.toList());
		methods.forEach(method -> log.debug("The method name is {}", method.getName()));
		return methods;
	}

	boolean isAnnotated(Method method) {
		return method.isAnnotationPresent(giis.retorch.annotations.AccessMode.class)
				|| method.isAnnotationPresent(AccessModes.class);
	}

	TestCase readTestCase(Method method, Class<?> testClass, Map<String, Resource> resources,
			ClassificationValidator validator) {
		return new TestCase(method.getName(), testClass, readAccessModes(method, resources, validator));
	}

	List<AccessMode> readAccessModes(Method method, Map<String, Resource> resources, ClassificationValidator validator) {
		List<giis.retorch.annotations.AccessMode> annotations = new ArrayList<>();
		giis.retorch.annotations.AccessMode single = method.getAnnotation(giis.retorch.annotations.AccessMode.class);
		if (single != null) {
			annotations.add(single);
		}
		AccessModes repeated = method.getAnnotation(AccessModes.class);
		if (repeated != null) {
			annotations.addAll(Arrays.asList(repeated.value()));
		}

		List<AccessMode> accessModes = new ArrayList<>();
		for (giis.retorch.annotations.AccessMode annotation : annotations) {
			if (validator.validateAccessMode(annotation, method.getName())) {
				Optional<Resource> resource = validator.getRequiredResource(annotation.resID(), resources);
				if (resource.isPresent()) {
					AccessMode accessMode = new AccessMode();
					accessMode.setConcurrency(annotation.concurrency());
					accessMode.setResource(resource.get());
					accessMode.setSharing(annotation.sharing());
					accessMode.setType(new AccessModeTypes(annotation.accessMode()));
					accessModes.add(accessMode);
				}
			}
		}
		return accessModes;
	}
}
