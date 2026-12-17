package org.oristool.rospino.computingNodes;

import org.jspecify.annotations.NonNull;
import org.oristool.eulero.modeling.stochastictime.UniformTime;

import java.util.ArrayList;
import java.util.List;

/** Grafi deterministici per gli scenari di test del placement. Ogni nodo ha un autoarco a ritardo zero. */
public final class GraphFixtures {
    private GraphFixtures() { }

    /** Albero di sei nodi e cinque archi. */
    public static NetworkGraph smallGraph() {
        return graph(6, new int[][]{
                {1, 2}, {2, 3}, {2, 4}, {4, 5}, {4, 6}
        });
    }

    /** Albero di venti nodi e diciannove archi. */
    public static NetworkGraph largeSparseGraph() {
        return graph(20, new int[][]{
                {1, 2}, {2, 3}, {2, 4}, {3, 5}, {3, 6},
                {4, 7}, {4, 8}, {5, 9}, {5, 10}, {6, 11},
                {7, 12}, {7, 13}, {8, 14}, {8, 15}, {9, 16},
                {10, 17}, {11, 18}, {12, 19}, {14, 20}
        });
    }

    /** Griglia di venti nodi con diagonali e quattro collegamenti aggiuntivi. */
    public static NetworkGraph largeDenseGraph() {
        List<int[]> edges = new ArrayList<>();
        for (int row = 0; row < 5; row++) {
            for (int column = 0; column < 4; column++) {
                int node = row * 4 + column + 1;
                if (column < 3) edges.add(new int[]{node, node + 1});
                if (row < 4) {
                    edges.add(new int[]{node, node + 4});
                    if (column < 3) edges.add(new int[]{node, node + 5});
                    if (column > 0) edges.add(new int[]{node, node + 3});
                }
            }
        }
        edges.add(new int[]{1, 10});
        edges.add(new int[]{4, 11});
        edges.add(new int[]{9, 18});
        edges.add(new int[]{12, 19});
        return graph(20, edges.toArray(new int[0][]));
    }

    /** I pesi degli archi tra nodi distinti sono ritardi deterministici da 1 a 10. */
    public static NetworkGraph graph(int count, int[][] edges) {
        var graph = new BidirectionalWeightedGraph<AbstractNode>();
        List<AbstractNode> nodes = new ArrayList<>();
        for (int id = 1; id <= count; id++) {
            AbstractNode node = new RospinoNode(id, 10);
            nodes.add(node);
            graph.addEdge(node, node, new UniformTime(0, 0));
        }
        for (int[] edge : edges) {
            addEdge(graph, nodes, edge[0] - 1, edge[1] - 1);
        }
        return new NetworkGraph(graph);
    }

    /**
     * Crea un grafo deterministico. Gli archi richiesti collegano nodi distinti;
     * gli autoarchi a ritardo zero sono aggiunti automaticamente e non contano.
     * I nodi sono collegati in catena prima di aggiungere gli archi rimanenti,
     * così ogni nodo è raggiungibile da tutti gli altri.
     *
     * @throws IllegalArgumentException se i valori sono negativi o il numero
     *         di archi non permette di costruire un grafo connesso semplice
     */
    public static NetworkGraph graph(int count, int edgeCount) {
        if (count < 0 || edgeCount < Math.max(0, count - 1)
                || edgeCount > (long) count * (count - 1) / 2) {
            throw new IllegalArgumentException("Numero di nodi o archi non valido");
        }
        var graph = new BidirectionalWeightedGraph<AbstractNode>();
        List<AbstractNode> nodes = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            AbstractNode node = new RospinoNode(i, 10);
            nodes.add(node);
            graph.addEdge(node, node, new UniformTime(0, 0));
        }
        int added = 0;
        for (int i = 0; i + 1 < count && added < edgeCount; i++) {
            addEdge(graph, nodes, i, i + 1);
            added++;
        }
        for (int i = 0; i < count && added < edgeCount; i++) {
            for (int j = i + 2; j < count && added < edgeCount; j++) {
                addEdge(graph, nodes, i, j);
                added++;
            }
        }
        return new NetworkGraph(graph);
    }

    private static void addEdge(@NonNull BidirectionalWeightedGraph<AbstractNode> graph,
                                List<AbstractNode> nodes, int i, int j) {
        int delay = 1 + (int) (((long) i + j) % 10);
        graph.addEdge(nodes.get(i), nodes.get(j), new UniformTime(delay, delay));
    }
}
