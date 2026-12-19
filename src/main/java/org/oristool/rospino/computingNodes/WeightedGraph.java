package org.oristool.rospino.computingNodes;

import org.oristool.eulero.modeling.stochastictime.StochasticTime;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** A weighted graph over nodes of type {@code N}. */
public interface WeightedGraph<N> {
    void addNode(N id);

    void addEdge(N from, N to, StochasticTime weight);

    Set<N> nodes();

    Set<N> keySet();

    boolean hasNode(N id);

    boolean hasEdge(N from, N to);

    Optional<StochasticTime> getWeight(N from, N to);

    int nodeCount();

    int edgeCount();

    Optional<List<N>> shortestPath(N from, N to);

    Optional<List<N>> shortestPathFromCache(N from, N to);

    Map<N, Map<N, List<N>>> getCacheShortestPath();

    Map<N, Map<N, StochasticTime>> getAdjacency();
}