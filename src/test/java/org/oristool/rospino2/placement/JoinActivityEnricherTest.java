package org.oristool.rospino2.placement;

import org.junit.jupiter.api.Test;
import org.oristool.eulero.modeling.Activity;
import org.oristool.eulero.modeling.Composite;
import org.oristool.eulero.modeling.Simple;
import org.oristool.eulero.modeling.activitytypes.ActivityEnumType;
import org.oristool.eulero.modeling.stochastictime.DeterministicTime;
import org.oristool.eulero.modeling.stochastictime.UniformTime;
import org.oristool.rospino2.computingNodes.AbstractNode;
import org.oristool.rospino2.computingNodes.BidirectionalWeightedGraph;
import org.oristool.rospino2.computingNodes.NetworkGraph;
import org.oristool.rospino2.computingNodes.RospinoNode;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JoinActivityEnricherTest {
    @Test
    void addsJoinsOnlyForAndToAndOrXorSequenceBoundaries() {
        Composite first = composite("first", ActivityEnumType.AND, simple("a"), simple("b"));
        Composite second = composite("second", ActivityEnumType.AND, simple("c"), simple("d"));
        Composite third = composite("third", ActivityEnumType.XOR, simple("e"), simple("f"));
        second.addPrecondition(first);
        third.addPrecondition(second);
        Composite root = composite("root", ActivityEnumType.SEQ, first, second, third);

        Service enriched = new JoinActivityEnricher().enrich(new Service(root));

        assertEquals(5, root.activities().size());
        Simple firstJoin = assertInstanceOf(Simple.class, root.activities().get(1));
        Simple secondJoin = assertInstanceOf(Simple.class, root.activities().get(3));
        assertEquals(BigDecimal.ZERO, assertInstanceOf(DeterministicTime.class, firstJoin.getPdf()).getValue());
        assertEquals(List.of(first), firstJoin.pre());
        assertEquals(List.of(firstJoin), second.pre());
        assertEquals(List.of(second), secondJoin.pre());
        assertEquals(List.of(secondJoin), third.pre());
        assertEquals(1, enriched.getResourcesPerSimple().get(firstJoin));
        assertEquals(1, enriched.getResourcesPerSimple().get(secondJoin));
        assertEquals(8, enriched.getResourcesPerSimple().size());
    }

    @Test
    void usesFirstSimpleOfFollowingSequenceAsJoinAndPreservesResources() {
        Composite parallel = composite("parallel", ActivityEnumType.AND, simple("a"), simple("b"));
        Simple entry = simple("entry");
        Composite nested = composite("nested", ActivityEnumType.SEQ, entry, simple("exit"));
        Composite root = composite("root", ActivityEnumType.SEQ, parallel, nested);
        Service original = new Service(root);
        original.setResourcesRequired(entry, 3);

        Service enriched = new JoinActivityEnricher().enrich(original);

        assertEquals(List.of(parallel, nested), root.activities());
        assertTrue(entry.pre().contains(parallel));
        assertEquals(3, enriched.getResourcesPerSimple().get(entry));
        assertEquals(4, enriched.getResourcesPerSimple().size());
    }

    @Test
    void builderPlacesGeneratedJoinWithoutConsumingCores() {
        Composite parallel = composite("parallel", ActivityEnumType.AND, simple("a"), simple("b"));
        Composite choices = composite("choices", ActivityEnumType.XOR, simple("c"), simple("d"));
        Composite root = composite("root", ActivityEnumType.SEQ, parallel, choices);
        Service original = new Service(root);
        RospinoNode node = new RospinoNode(1, 6);
        BidirectionalWeightedGraph<AbstractNode> graph = new BidirectionalWeightedGraph<>();
        graph.addNode(node);
        SimplePlacementBuilder builder = new SimplePlacementBuilder();
        builder.setWorkflow(original);
        builder.setNetworkGraph(new NetworkGraph(graph));

        Placement placement = builder.build();

        Simple join = assertInstanceOf(Simple.class, root.activities().get(1));
        assertSame(node, placement.getAssignments().get(join));
        assertEquals(1, placement.getWorkflow().getResourcesPerSimple().get(join));
        assertEquals(1.0, node.getAvailableCores());
        assertEquals(3, root.activities().size());
        assertEquals(3, new JoinActivityEnricher().enrich(original).getActivity().activities().size());
    }

    @Test
    void findsAndAtEndOfNestedSequenceAndUsesExplicitJoinForParallelEntry() {
        Composite parallel = composite("parallel", ActivityEnumType.AND, simple("a"), simple("b"));
        Composite prefix = composite("prefix", ActivityEnumType.SEQ, simple("start"), parallel);
        Composite destination = composite("destination", ActivityEnumType.SEQ,
                composite("branches", ActivityEnumType.XOR, simple("x"), simple("y")), simple("end"));
        Composite root = composite("root", ActivityEnumType.SEQ, prefix, destination);

        Service enriched = new JoinActivityEnricher().enrich(new Service(root));

        Simple join = assertInstanceOf(Simple.class, root.activities().get(1));
        assertEquals(List.of(prefix), join.pre());
        assertEquals(List.of(join), destination.pre());
        assertEquals(1, enriched.getResourcesPerSimple().get(join));
    }

    private static Simple simple(String name) {
        return new Simple(name, new UniformTime(1, 1));
    }

    private static Composite composite(String name, ActivityEnumType type, Activity... children) {
        Composite result = new Composite();
        result.setName(name);
        result.setEnumType(type);
        result.setActivities(List.of(children));
        return result;
    }
}