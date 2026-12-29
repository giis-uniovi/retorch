/*
 * Copyright (c) Software Engineering Research Group (GIIS), University of Oviedo.
 * All intellectual property rights on this file belong to GIIS.
 */
package giis.retorch.orchestration;

import giis.retorch.orchestration.model.Activity;
import giis.retorch.orchestration.model.TJob;
import giis.retorch.orchestration.model.TestCase;
import giis.retorch.orchestration.testdata.AggregatorClassTests;

import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;

/**
 * {@code OrchestratorUtils} class contains several support methods that create different lists of ordered {@code Activity} in
 * order to use them during the {@code Orchestrator} unitary test cases.
 */
public class OrchestratorUtils extends GenericUtils {

    public List<Activity> getListComplexActivities() {
        Activity actZero = this.getFullFillActivity("ActZero");
        Activity actOne = this.getFullFillActivity("ActOne");
        actOne.addPredecessor(actZero);
        Activity actTwo = this.getFullFillActivity("ActTwo");
        actTwo.addPredecessor(actZero);
        Activity actThree = this.getFullFillActivity("ActThree");
        actThree.addPredecessor(actZero);
        Activity actFour = this.getEmptyActivity();
        actFour.addPredecessor(actOne);
        actFour.addPredecessor(actTwo);
        actFour.addPredecessor(actThree);
        Activity actFive = this.getFullFillActivity("ActFive");
        actFive.addPredecessor(actFour);
        Activity actSix = this.getFullFillActivity("ActSix");
        actSix.addPredecessor(actFour);
        Activity actSeven = this.getFullFillActivity("ActSeven");
        actSeven.addPredecessor(actFive);
        actSeven.addPredecessor(actSix);
        Activity actEight = this.getFullFillActivity("ActEight");
        actEight.addPredecessor(actSeven);
        Activity actNine = this.getFullFillActivity("ActNine");
        actNine.addPredecessor(actEight);
        Activity actTen = this.getFullFillActivity("ActTen");
        actTen.addPredecessor(actEight);

        return new LinkedList<>(Arrays.asList(actZero, actOne, actTwo, actThree, actFour, actFive, actSix, actSeven, actEight, actNine, actTen));
    }

    private Activity getFullFillActivity(String initialParticleTestCases) {
        TJob tJobTwo = new TJob();
        tJobTwo.addTestCase(new TestCase("t" + initialParticleTestCases + "FiveSch", AggregatorClassTests.class, Arrays.asList(
                this.getAccessModeLightElasticResource(), this.getMediumInelasticAccessMode())));
        tJobTwo.addTestCase(new TestCase("t" + initialParticleTestCases + "tFourSch", AggregatorClassTests.class, Arrays.asList(
                this.getMediumElasticAccessMode(), this.getMediumInelasticAccessMode())));
        tJobTwo.addTestCase(new TestCase("t" + initialParticleTestCases + "tThreeSch", AggregatorClassTests.class, Arrays.asList(
                this.getMediumElasticAccessMode(), this.getMediumInelasticAccessMode())));
        tJobTwo.addResource(this.getMediumInelasticResource());
        tJobTwo.addResource(this.getMediumElasticResource());

        return new Activity(tJobTwo);
    }

    private Activity getEmptyActivity() {
        return new Activity(new TJob());
    }

    public List<Activity> getListSimpleActivities() {
        List<Activity> listOutputActivities = new LinkedList<>();
        listOutputActivities.add(this.getFullFillActivity("ActSimpleOne"));
        listOutputActivities.add(this.getFullFillActivity("ActSimpleTwo"));
        listOutputActivities.add(this.getFullFillActivity("ActSimpleThree"));
        listOutputActivities.add(this.getFullFillActivity("ActSimpleFour"));
        listOutputActivities.add(this.getFullFillActivity("ActSimpleFive"));

        return listOutputActivities;
    }

    public List<Activity> getNotValidActivities() {
        List<Activity> listOutputActivities = new LinkedList<>();
        Activity actOne = this.getFullFillActivity("ActNotValidOne");
        Activity actTwo = this.getFullFillActivity("ActNotValidOne");
        actOne.addPredecessor(actTwo);
        actTwo.addPredecessor(actOne);
        listOutputActivities.add(actOne);
        listOutputActivities.add(actTwo);

        return listOutputActivities;
    }
}
