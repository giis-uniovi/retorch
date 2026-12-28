/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration.model;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * The {@code ElasticityModel} class represents the Elasticity Model of one {@code Resource}. It defines the Elasticity
 * Model attributes: the id, the upper bound of {@code Resource} that we can instantiate and its individual cost.
 */
public class ElasticityModel {

    private String elasticityID;
    private int elasticity;
    private double elasticityCost;

    public ElasticityModel(String idElasticity) {this.elasticityID = idElasticity;}

    /**
     * Elasticity model constructor
     * @param elasticity     Integer with the maximum amount of resources that can be deployed
     * @param elasticityCost Double with the cost of one instance deployment
     * @param elasticityID   String with the ElasticityID
     */
    public ElasticityModel(@JsonProperty("elasticityID") String elasticityID,
                           @JsonProperty("elasticity") int elasticity,
                           @JsonProperty("elasticityCost") double elasticityCost) {
        this.elasticityID = elasticityID;
        this.elasticity = elasticity;
        this.elasticityCost = elasticityCost;
    }

    @Override
    public int hashCode() {
        return Objects.hash(elasticityID, elasticity, elasticityCost == 0 ? 0.0 : elasticityCost);
    }

    @Override
    public String toString() {
        return "elas{" + "'" + elasticityID + '\'' + ", e=" + elasticity + ", cost=" + elasticityCost + '}';
    }

    @Override
    public boolean equals(Object obj) {
        if ((obj == null) ||(!obj.getClass().equals(this.getClass()))) return false;
        ElasticityModel currentType = ((ElasticityModel) obj);
        double otherCost = currentType.getElasticityCost();
        return currentType.getElasticity() == this.elasticity &&
                (otherCost == elasticityCost || Double.compare(otherCost, elasticityCost) == 0) &&
                Objects.equals(currentType.getElasticityID(), this.getElasticityID());
    }

    public int getElasticity() {
        return elasticity;
    }
    public double getElasticityCost() {
        return elasticityCost;
    }
    public String getElasticityID() {
        return elasticityID;
    }

    public void setElasticityID(String elasticityID) {
        this.elasticityID = elasticityID;
    }
    public void setElasticityCost(double elasticityCost) {
        this.elasticityCost = elasticityCost;
    }
    public void setElasticity(int elasticity) {
        this.elasticity = elasticity;
    }

}
