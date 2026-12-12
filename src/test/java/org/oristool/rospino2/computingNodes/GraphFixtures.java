package org.oristool.rospino2.computingNodes;

import org.oristool.eulero.modeling.stochastictime.UniformTime;

import java.util.ArrayList;
import java.util.List;

/** Grafi deterministici per gli scenari di test del placement. Ogni nodo ha un autoarco a ritardo zero. */
public final class GraphFixtures {
    private GraphFixtures() { }

    /** Tre nodi collegati in catena da due archi tra nodi distinti. */
    public static NetworkGraph smallGraph() {
        return graph(3, 2);
    }

    /** Cinquanta nodi collegati in catena da 49 archi tra nodi distinti. */
    public static NetworkGraph largeSparseGraph() {
        return graph(50, 49);
    }

    /** Grafo completo di 50 nodi e 1225 archi tra nodi distinti. */
    public static NetworkGraph largeDenseGraph() {
        return graph(50, 1225);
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

    private static void addEdge(BidirectionalWeightedGraph<AbstractNode> graph,
                                List<AbstractNode> nodes, int i, int j) {
        int delay = 1 + (int) (((long) i + j) % 10);
        graph.addEdge(nodes.get(i), nodes.get(j), new UniformTime(delay, delay));
    }
}
