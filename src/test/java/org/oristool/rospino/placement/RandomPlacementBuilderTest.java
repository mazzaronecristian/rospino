package org.oristool.rospino.placement;

import org.junit.jupiter.api.Test;
import org.oristool.eulero.modeling.Composite;
import org.oristool.eulero.modeling.ModelFactory;
import org.oristool.eulero.modeling.Simple;
import org.oristool.eulero.modeling.stochastictime.UniformTime;
import org.oristool.rospino.computingNodes.AbstractNode;
import org.oristool.rospino.computingNodes.BidirectionalWeightedGraph;
import org.oristool.rospino.computingNodes.NetworkGraph;
import org.oristool.rospino.computingNodes.RospinoNode;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class RandomPlacementBuilderTest {
    private static Simple simple(String name) {
        return new Simple(name, new UniformTime(1, 1));
    }

    @Test
    void assignsDependentActivitiesOnDisconnectedNodes() {
        Simple a = simple("a");
        Simple b = simple("b");
        b.addPrecondition(a);
        RospinoNode first = new RospinoNode(1, 1);
        RospinoNode second = new RospinoNode(2, 1);
        BidirectionalWeightedGraph<AbstractNode> graph = new BidirectionalWeightedGraph<>();
        graph.addNode(first);
        graph.addNode(second);
        RandomPlacementBuilder builder = new RandomPlacementBuilder(new Random(1));
        builder.setWorkflow(new Service(ModelFactory.sequence(a, b)));
        builder.setNetworkGraph(new NetworkGraph(graph));

        Placement placement = builder.build();

        assertNotEquals(placement.getAssignments().get(a), placement.getAssignments().get(b));
        assertEquals(0.0, first.getAvailableCores());
        assertEquals(0.0, second.getAvailableCores());
    }

    @Test
    void failedPlacementDoesNotReserveCores() {
        RospinoNode node = new RospinoNode(1, 1);
        BidirectionalWeightedGraph<AbstractNode> graph = new BidirectionalWeightedGraph<>();
        graph.addNode(node);
        RandomPlacementBuilder builder = new RandomPlacementBuilder(new Random(1));
        builder.setWorkflow(new Service(ModelFactory.sequence(simple("a"), simple("b"))));
        builder.setNetworkGraph(new NetworkGraph(graph));

        assertThrows(IllegalStateException.class, builder::build);
        assertEquals(1.0, node.getAvailableCores());
    }

    @Test
    void placesGeneratedJoin() {
        Composite root = ModelFactory.sequence(
                ModelFactory.forkJoin(simple("a"), simple("b")),
                ModelFactory.forkJoin(simple("c"), simple("d")));
        RospinoNode node = new RospinoNode(1, 5);
        BidirectionalWeightedGraph<AbstractNode> graph = new BidirectionalWeightedGraph<>();
        graph.addNode(node);
        RandomPlacementBuilder builder = new RandomPlacementBuilder(new Random(1));
        builder.setWorkflow(new Service(root));
        builder.setNetworkGraph(new NetworkGraph(graph));

        Placement placement = builder.build();

        Simple join = assertInstanceOf(Simple.class, root.activities().get(1));
        assertSame(node, placement.getAssignments().get(join));
        assertEquals(5, placement.getAssignments().size());
    }
}
