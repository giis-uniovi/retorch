/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.classifier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;

import giis.retorch.annotations.AccessMode;
import giis.retorch.orchestration.exception.InvalidSystemException;
import giis.retorch.orchestration.model.AccessModeTypes;
import giis.retorch.orchestration.model.ElasticityModel;
import giis.retorch.orchestration.model.Resource;
import giis.retorch.orchestration.model.TestCase;

/** Validates resources and access modes and records diagnostics for one classifier operation. */
final class ClassificationValidator {
	private static final String NOT_SPECIFIED = "None";
	private static final int NOT_SPECIFIED_NUMBER = -1;
	private static final String NOT_PRESENT = " is not present";
	private static final String DOES_NOT_EXIST = " doesn't exist";

	private final Logger log;
	private final Set<String> problems = new LinkedHashSet<>();

	ClassificationValidator(Logger log) {
		this.log = log;
	}

	void throwIfInvalid(String systemName, boolean lenient) throws InvalidSystemException {
		if (!lenient && !problems.isEmpty()) {
			throw new InvalidSystemException("The annotated tests of the system " + systemName + " are not valid",
					new ArrayList<>(problems));
		}
	}

	Map<String, Resource> validateResources(Collection<Resource> resources) {
		Map<String, Resource> validated = new LinkedHashMap<>();
		for (Resource resource : resources) {
			if (validateResource(resource)) {
				validated.put(resource.getResourceID(), resource);
			}
		}
		// Removing a resource can invalidate another resource that names it as a replacement.
		boolean removed;
		do {
			removed = false;
			Iterator<Resource> iterator = validated.values().iterator();
			while (iterator.hasNext()) {
				Resource resource = iterator.next();
				if (!validated.keySet().containsAll(resource.getReplaceable())) {
					report("The Replaceable of resource " + resource.getResourceID() + DOES_NOT_EXIST);
					iterator.remove();
					removed = true;
				}
			}
		} while (removed);
		return validated;
	}

	private boolean validateResource(Resource resource) {
		if (resource == null) {
			report("A resource definition is missing");
			return false;
		}
		String id = resource.getResourceID();
		List<String> messages = new ArrayList<>();
		List<String> hierarchy = resource.getHierarchyParent();
		if (hierarchy == null || hierarchy.contains(NOT_SPECIFIED)) {
			messages.add("The Hierarchy Parent Attribute in resource " + id + NOT_PRESENT);
		}
		List<String> replaceable = resource.getReplaceable();
		if (replaceable == null || (replaceable.size() == 1 && NOT_SPECIFIED.equals(replaceable.get(0)))) {
			messages.add("The Replaceable Attribute in resource " + id + NOT_PRESENT);
		}
		if (isMissing(id)) {
			messages.add("The ResourceID Attribute in the res:" + id + " " + NOT_PRESENT);
		}
		if (hierarchy != null && hierarchy.size() > 1) {
			messages.add("Resource " + id + " has more than one hierarchy parent");
		}
		checkElasticity(resource.getElasticityModel(), id, messages);
		return report(messages);
	}

	private void checkElasticity(ElasticityModel model, String id, List<String> messages) {
		if (model == null || (isMissing(model.getElasticityID()) && model.getElasticity() == NOT_SPECIFIED_NUMBER
				&& model.getElasticityCost() == NOT_SPECIFIED_NUMBER)) {
			messages.add("No Elasticity Annotation Specified in the resource " + id);
			return;
		}
		if (isMissing(model.getElasticityID())) {
			messages.add("The ElasticityId Attribute in the resource " + id + " " + NOT_PRESENT);
		}
		if (model.getElasticity() == NOT_SPECIFIED_NUMBER) {
			messages.add("The Elasticity Attribute in the resource " + id + NOT_PRESENT);
		} else if (model.getElasticity() <= 0) {
			messages.add("The Specified Elasticity  in resource " + id + " is not valid");
		}
		if (model.getElasticityCost() == NOT_SPECIFIED_NUMBER) {
			messages.add("The Elasticity Cost Attribute in resource  " + id + NOT_PRESENT);
		} else if (model.getElasticityCost() < 0) {
			messages.add("The Specified Elasticity Cost in resource " + id + " is not valid");
		}
	}

	boolean validateAccessMode(AccessMode annotation, String methodName) {
		List<String> messages = new ArrayList<>();
		int concurrency = annotation.concurrency();
		if (concurrency == NOT_SPECIFIED_NUMBER) {
			messages.add("The Concurrency Attribute in method " + methodName + NOT_PRESENT);
		}
		if (annotation.sharing() && concurrency < 2) {
			messages.add("Invalid Concurrency in method " + methodName + ": shareable resource with concurrency < 2");
		} else if (!annotation.sharing() && concurrency > 1) {
			messages.add("Invalid Concurrency in method " + methodName + ": non-shareable resource with concurrency > 1");
		}
		if (isMissing(annotation.resID())) {
			messages.add("The ResourceID Attribute in method " + methodName + NOT_PRESENT);
		}
		String type = annotation.accessMode();
		if (!AccessModeTypes.isValidAccessMode(type)) {
			messages.add("The AccessModeType in method " + methodName
					+ ("NOASSIGNED".equals(type) ? " is not specified" : DOES_NOT_EXIST));
		}
		return report(messages);
	}

	Optional<Resource> getRequiredResource(String id, Map<String, Resource> resources) {
		Resource resource = resources.get(id);
		if (resource == null) {
			report("The resource " + id + " is not tagged");
		}
		return Optional.ofNullable(resource);
	}

	boolean validateTestCase(TestCase testCase) {
		if (testCase.getAccessMode() == null || testCase.getAccessMode().isEmpty()) {
			report("The test method " + testCase.getName() + " has no access mode");
			return false;
		}
		return true;
	}

	private static boolean isMissing(String value) {
		return value == null || value.trim().isEmpty() || NOT_SPECIFIED.equals(value);
	}

	private boolean report(List<String> messages) {
		messages.forEach(this::report);
		return messages.isEmpty();
	}

	private void report(String message) {
		log.error(message);
		problems.add(message);
	}
}
