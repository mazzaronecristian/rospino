package org.oristool.rospino.computingNodes;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GraphFixturesTest {
    @Test
    void configuresCoresExplicitlyInNodeIdOrder() {
        NetworkGraph small = GraphFixtures.smallGraph(2, 4, 8, 1, 3, 6);
        int[] smallCores = {2, 4, 8, 1, 3, 6};
        for (AbstractNode node : small.getNodes()) {
            assertEquals(smallCores[node.getId() - 1], node.getTotalCores());
            assertEquals(node.getTotalCores(), node.getAvailableCores());
        }
        for (AbstractNode node : GraphFixtures.graph(3, 2, 3, 5, 7).getNodes()) {
            assertEquals(new int[]{3, 5, 7}[node.getId()], node.getTotalCores());
        }
        for (AbstractNode node : GraphFixtures.graph(2, new int[][]{{1, 2}}, 4, 9).getNodes()) {
            assertEquals(new int[]{4, 9}[node.getId() - 1], node.getTotalCores());
        }
        int[] twenty = new int[20];
        twenty[19] = 9;
        for (NetworkGraph graph : new NetworkGraph[]{GraphFixtures.largeSparseGraph(twenty),
                GraphFixtures.largeDenseGraph(twenty)}) {
            for (AbstractNode node : graph.getNodes()) {
                assertEquals(twenty[node.getId() - 1], node.getTotalCores());
            }
        }
        assertThrows(IllegalArgumentException.class, () -> GraphFixtures.smallGraph(1, 2));
        assertThrows(IllegalArgumentException.class, () -> GraphFixtures.smallGraph(1, 2, 3, 4, 5, -1));
    }

    @Test
    void configuresUniformAndPerNodeCores() {
        for (NetworkGraph graph : new NetworkGraph[]{GraphFixtures.smallGraph(4),
                GraphFixtures.largeSparseGraph(4), GraphFixtures.largeDenseGraph(4),
                GraphFixtures.graph(3, 2, 4), GraphFixtures.graph(3, new int[][]{{1, 2}}, 4)}) {
            for (AbstractNode node : graph.getNodes()) {
                assertEquals(4, node.getTotalCores());
                assertEquals(4, node.getAvailableCores());
            }
        }
        for (AbstractNode node : GraphFixtures.smallGraph(id -> id + 2).getNodes()) {
            assertEquals(node.getId() + 2, node.getTotalCores());
        }
        for (AbstractNode node : GraphFixtures.graph(3, 2, id -> id + 3).getNodes()) {
            assertEquals(node.getId() + 3, node.getAvailableCores());
        }
        assertThrows(IllegalArgumentException.class, () -> GraphFixtures.smallGraph(-1));
        assertThrows(IllegalArgumentException.class, () -> GraphFixtures.graph(3, 2, id -> -1));
        assertEquals(10, GraphFixtures.smallGraph().getNodes().iterator().next().getTotalCores());
    }

    @Test
    void createsConnectedGraphsWithRequestedNumberOfEdges() {
        for (int edges : new int[]{4, 6, 10}) {
            NetworkGraph network = GraphFixtures.graph(5, edges);
            var graph = network.getGraph();
            assertEquals(5, network.getNodes().size());
            assertEquals(edges + 5, graph.edgeCount());
            for (AbstractNode from : network.getNodes()) {
                for (AbstractNode to : network.getNodes()) {
                    assertTrue(graph.bestPath(from, to).isPresent());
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
