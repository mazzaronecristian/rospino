package org.oristool.rospino2.computingNodes;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GraphFixturesTest {
    @Test
    void createsConnectedGraphsWithRequestedNumberOfEdges() {
        for (int edges : new int[]{4, 6, 10}) {
            NetworkGraph network = GraphFixtures.graph(5, edges);
            var graph = network.getGraph();
            assertEquals(5, network.getNodes().size());
            assertEquals(edges + 5, graph.edgeCount());
            for (AbstractNode from : network.getNodes()) {
                for (AbstractNode to : network.getNodes()) {
                    assertTrue(graph.shortestPath(from, to).isPresent());
                }
            }
        }
    }

    @Test
    void rejectsGraphsThatCannotBeConnected() {
        assertThrows(IllegalArgumentException.class, () -> GraphFixtures.graph(5, 3));
        assertThrows(IllegalArgumentException.class, () -> GraphFixtures.graph(5, 11));
        assertThrows(IllegalArgumentException.class, () -> GraphFixtures.graph(-1, 0));
        assertEquals(0, GraphFixtures.graph(0, 0).getNodes().size());
        assertEquals(1, GraphFixtures.graph(1, 0).getNodes().size());
    }
}
