/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Marker;
import org.slf4j.MarkerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Objects;

/**
 * The {@code Resource} class represents a Resource required by one or more {@code TestCases}. Provides the different
 * Resource attributes: identifier, hierarchy Parent, {@code Resource} that can replace it, the minimal {@code Capacity}
 * required,the {@code ElasticityModel}, the type and its docker image.
 */
public class Resource {

    public enum type {PHYSICAL, LOGICAL, COMPUTATIONAL}

    private static final Comparator<String> BY_REPLACEMENT_ID = String.CASE_INSENSITIVE_ORDER;
    private static final Comparator<Capacity> BY_CAPACITY_NAME = Comparator.comparing(Capacity::getName);

    Marker errorMarker = MarkerFactory.getMarker("Error");
    private String resourceID;
    private List<String> hierarchyParent = new LinkedList<>();
    private List<String> replaceable = new LinkedList<>();
    private List<Capacity> minimalCapacities = new ArrayList<>();
    private ElasticityModel elasticityModel;
    private type resourceType = type.LOGICAL;
    private String dockerImage;

    public Resource(String resourceID) {
        this.resourceID = resourceID;
    }

    public Resource() {}

    /**
     * Resource constructor
     * @param resourceID      String with the resource identifier
     * @param elasticityModel Resource Elasticity model
     * @param replaceable     List with the ids of those resources that could replace the resource
     * @param resourceType    type of the resource (LOGICAL, PHYSICAL or COMPUTATIONAL)
     * @param hierarchyParent String with the  resource hierarchical parent
     * @param minimalCapacities Optional (may be null or absent in the JSON): the minimal {@link Capacity} required by
     *                          the resource, only an estimate; the real usage is measured when the pipeline runs
     * @param dockerImage String with the Resource docker image name
     */
    public Resource(@JsonProperty("resourceId") String resourceID,
                    @JsonProperty("hierarchyParent") List<String> hierarchyParent,
                    @JsonProperty("replaceable") List<String> replaceable,
                    @JsonProperty("elasticityModel") ElasticityModel elasticityModel,
                    @JsonProperty("resourceType") type resourceType,
                    @JsonProperty("minimalCapacities")List<Capacity> minimalCapacities,
                    @JsonProperty("dockerImage") String dockerImage) {
        this.resourceID = resourceID;
        this.hierarchyParent = copyHierarchy(hierarchyParent);
        this.replaceable = sortedIds(replaceable);
        this.elasticityModel = elasticityModel;
        this.resourceType = resourceType;
        this.minimalCapacities = sortedCapacities(minimalCapacities);
        this.dockerImage=dockerImage;
    }

    public Resource(Resource resource) {
        this.dockerImage = resource.dockerImage;
        this.elasticityModel = resource.getElasticityModel();
        this.errorMarker = resource.errorMarker;
        this.hierarchyParent = copyHierarchy(resource.getHierarchyParent());
        this.minimalCapacities = new ArrayList<>(resource.getMinimalCapacities());
        this.replaceable = new LinkedList<>(resource.getReplaceable());
        this.resourceID = resource.getResourceID();
        this.resourceType = resource.getResourceType();
    }

    @Override
    public int hashCode() {
        return Objects.hash(resourceID, resourceType);
    }

    @Override
    public String toString() {
        return "res{" + this.getResourceID() + '\'' + ", p=" + this.getHierarchyParent() + ", r=" + this.getReplaceable() + ", " + this.getElasticityModel() + ", " +
                this.getResourceType()+","+this.getMinimalCapacities()+ "}";
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == null || !obj.getClass().equals(this.getClass())) return false;
        Resource resClass = (Resource) obj;
        if (!Objects.equals(this.elasticityModel, resClass.elasticityModel)) {
            return false;
        }
        if ((!containsAllReplaceableElements(this.replaceable, resClass.getReplaceable())) ||
                (!Objects.equals(this.hierarchyParent, resClass.hierarchyParent)) ||
                (!Objects.equals(this.getResourceType(), resClass.getResourceType()))) return false;
        return Objects.equals(this.getResourceID(), resClass.getResourceID());
    }

    public String getDockerImage() {return dockerImage;}
    public ElasticityModel getElasticityModel() {return elasticityModel;}
    public List<String> getHierarchyParent() {return hierarchyParent;}
    public List<Capacity> getMinimalCapacities() {return minimalCapacities;}
    public String getResourceID() {return resourceID;}
    public type getResourceType() {return resourceType;}
    public List<String> getReplaceable() {return replaceable;}

    public void setDockerImage(String dockerImage) {this.dockerImage = dockerImage;}
    public void setElasticityModel(ElasticityModel elasticityModel) {this.elasticityModel = elasticityModel;}
    public void setHierarchyParent(List<String> hierarchyParent) {this.hierarchyParent = copyHierarchy(hierarchyParent);}
    public void setMinimalCapacities(List<Capacity> minimalCapacities) {
        this.minimalCapacities = sortedCapacities(minimalCapacities);
    }
    public void setReplaceable(List<String> replaceable) {this.replaceable = sortedIds(replaceable);}
    public void setResourceID(String resourceID) {this.resourceID = resourceID;}
    public void setResourceType(type resourceType) {this.resourceType = resourceType;}

    public void addHierarchyParent(String idResource) {
        this.hierarchyParent.add(idResource);
    }

    public void addReplaceableResource(String resourceID) {
        this.replaceable.add(resourceID);
        this.replaceable.sort(BY_REPLACEMENT_ID);
    }

    private static List<String> copyHierarchy(List<String> hierarchy) {
        return hierarchy == null ? null : new LinkedList<>(hierarchy);
    }

    /** Sorted copy (case insensitive), so the getters never mutate; null becomes an empty list. */
    private static List<String> sortedIds(List<String> ids) {
        if (ids == null) return new LinkedList<>();
        List<String> copy = new LinkedList<>(ids);
        copy.sort(BY_REPLACEMENT_ID);
        return copy;
    }

    private static List<Capacity> sortedCapacities(List<Capacity> capacities) {
        List<Capacity> copy = capacities == null ? new ArrayList<>() : new ArrayList<>(capacities);
        copy.sort(BY_CAPACITY_NAME);
        return copy;
    }

    public boolean containsAllReplaceableElements(List<String> listOne, List<String> listTwo) {
        return new HashSet<>(listOne).equals(new HashSet<>(listTwo));
    }

}
