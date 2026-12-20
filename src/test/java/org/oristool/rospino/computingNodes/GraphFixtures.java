package org.oristool.rospino.computingNodes;

import org.jspecify.annotations.NonNull;
import org.oristool.eulero.modeling.stochastictime.UniformTime;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.IntUnaryOperator;

/** Grafi deterministici per gli scenari di test del placement. Ogni nodo ha un autoarco a ritardo zero. */
public final class GraphFixtures {
    private GraphFixtures() { }

    /** Albero di sei nodi e cinque archi. */
    public static NetworkGraph smallGraph() {
        return smallGraph(10);
    }

    public static NetworkGraph smallGraph(int cores) {
        return smallGraph(constantCores(cores));
    }

    /** Un valore per nodo, in ordine di ID da 1 a 6. */
    public static NetworkGraph smallGraph(int... coresPerNode) {
        return smallGraph(coresById(coresPerNode, 6, 1));
    }

    public static NetworkGraph smallGraph(IntUnaryOperator coresById) {
        return graph(6, new int[][]{
                {1, 2}, {2, 3}, {2, 4}, {4, 5}, {4, 6}
        }, coresById);
    }

    /** Albero di venti nodi e diciannove archi. */
    public static NetworkGraph largeSparseGraph() {
        return largeSparseGraph(10);
    }

    public static NetworkGraph largeSparseGraph(int cores) {
        return largeSparseGraph(constantCores(cores));
    }

    /** Un valore per nodo, in ordine di ID da 1 a 20. */
    public static NetworkGraph largeSparseGraph(int... coresPerNode) {
        return largeSparseGraph(coresById(coresPerNode, 20, 1));
    }

    public static NetworkGraph largeSparseGraph(IntUnaryOperator coresById) {
        return graph(20, new int[][]{
                {1, 2}, {2, 3}, {2, 4}, {3, 5}, {3, 6},
                {4, 7}, {4, 8}, {5, 9}, {5, 10}, {6, 11},
                {7, 12}, {7, 13}, {8, 14}, {8, 15}, {9, 16},
                {10, 17}, {11, 18}, {12, 19}, {14, 20}
        }, coresById);
    }

    /** Griglia di venti nodi con diagonali e quattro collegamenti aggiuntivi. */
    public static NetworkGraph largeDenseGraph() {
        return largeDenseGraph(10);
    }

    public static NetworkGraph largeDenseGraph(int cores) {
        return largeDenseGraph(constantCores(cores));
    }

    /** Un valore per nodo, in ordine di ID da 1 a 20. */
    public static NetworkGraph largeDenseGraph(int... coresPerNode) {
        return largeDenseGraph(coresById(coresPerNode, 20, 1));
    }

    public static NetworkGraph largeDenseGraph(IntUnaryOperator coresById) {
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
        return graph(20, edges.toArray(new int[0][]), coresById);
    }

    /** I pesi degli archi tra nodi distinti sono ritardi deterministici da 1 a 10. */
    public static NetworkGraph graph(int count, int[][] edges) {
        return graph(count, edges, 10);
    }

    public static NetworkGraph graph(int count, int[][] edges, int cores) {
        return graph(count, edges, constantCores(cores));
    }

    /** Un valore per nodo, in ordine di ID da 1 a count. */
    public static NetworkGraph graph(int count, int[][] edges, int... coresPerNode) {
        return graph(count, edges, coresById(coresPerNode, count, 1));
    }

    /** Imposta i core tramite l'ID del nodo, numerato da 1 a count. */
    public static NetworkGraph graph(int count, int[][] edges, IntUnaryOperator coresById) {
        Objects.requireNonNull(coresById, "Funzione dei core mancante");
        var graph = new BidirectionalWeightedGraph<AbstractNode>();
        List<AbstractNode> nodes = new ArrayList<>();
        for (int id = 1; id <= count; id++) {
            AbstractNode node = new RospinoNode(id, checkedCores(coresById.applyAsInt(id)));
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
        return graph(count, edgeCount, 10);
    }

    public static NetworkGraph graph(int count, int edgeCount, int cores) {
        return graph(count, edgeCount, constantCores(cores));
    }

    /** Un valore per nodo, in ordine di ID da 0 a count - 1. */
    public static NetworkGraph graph(int count, int edgeCount, int... coresPerNode) {
        return graph(count, edgeCount, coresById(coresPerNode, count, 0));
    }

    /** Imposta i core tramite l'ID del nodo, numerato da 0 a count - 1. */
    public static NetworkGraph graph(int count, int edgeCount, IntUnaryOperator coresById) {
        Objects.requireNonNull(coresById, "Funzione dei core mancante");
        if (count < 0 || edgeCount < Math.max(0, count - 1)
                || edgeCount > (long) count * (count - 1) / 2) {
            throw new IllegalArgumentException("Numero di nodi o archi non valido");
        }
        var graph = new BidirectionalWeightedGraph<AbstractNode>();
        List<AbstractNode> nodes = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            AbstractNode node = new RospinoNode(i, checkedCores(coresById.applyAsInt(i)));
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

    private static IntUnaryOperator constantCores(int cores) {
        checkedCores(cores);
        return id -> cores;
    }

    private static IntUnaryOperator coresById(int[] coresPerNode, int count, int firstId) {
        Objects.requireNonNull(coresPerNode, "Elenco dei core mancante");
        if (count < 0 || coresPerNode.length != count) {
            throw new IllegalArgumentException("Serve un valore di core per ogni nodo");
        }
        int[] cores = coresPerNode.clone();
        for (int value : cores) checkedCores(value);
        return id -> cores[id - firstId];
    }

    private static int checkedCores(int cores) {
        if (cores < 0) throw new IllegalArgumentException("Il numero di core non può essere negativo");
        return cores;
    }

    private static void addEdge(@NonNull BidirectionalWeightedGraph<AbstractNode> graph,
                                List<AbstractNode> nodes, int i, int j) {
        int delay = 1 + (int) (((long) i + j) % 10);
        graph.addEdge(nodes.get(i), nodes.get(j), new UniformTime(delay, delay));
    }
}
