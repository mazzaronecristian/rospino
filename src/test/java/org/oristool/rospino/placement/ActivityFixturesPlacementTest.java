package org.oristool.rospino.placement;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.oristool.eulero.modeling.Composite;
import org.oristool.rospino.computingNodes.GraphFixtures;
import org.oristool.rospino.computingNodes.NetworkGraph;

import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class ActivityFixturesPlacementTest {
    static Stream<org.junit.jupiter.params.provider.Arguments> scenarios() {
        List<Supplier<Composite>> activities = List.of(
                ActivityFixtures::sequence,
                ActivityFixtures::choiceThenSequence,
                ActivityFixtures::parallelSequences,
                ActivityFixtures::choiceWithParallelBranch,
                ActivityFixtures::nestedParallelChoices,
                ActivityFixtures::threeParallelBranches,
                ActivityFixtures::complexAlternativePaths,
                ActivityFixtures::consecutiveParallelStages);
        List<Supplier<NetworkGraph>> graphs = List.of(
                GraphFixtures::smallGraph, GraphFixtures::largeSparseGraph, GraphFixtures::largeDenseGraph);
        return activities.stream().flatMap(activity -> graphs.stream()
                .map(graph -> org.junit.jupiter.params.provider.Arguments.of(activity, graph)));
    }

    @ParameterizedTest
    @MethodSource("scenarios")
    void placeActivities(Supplier<Composite> activity,
                         Supplier<NetworkGraph> graph) {
        GreedyPlacementBuilder builder = new GreedyPlacementBuilder();
        builder.setWorkflow(new Service(activity.get()));
        builder.setNetworkGraph(graph.get());
        assertDoesNotThrow(builder::build);
    }

}