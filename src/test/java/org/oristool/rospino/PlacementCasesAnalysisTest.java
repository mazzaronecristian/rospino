package org.oristool.rospino;

import org.junit.jupiter.api.Test;
import org.oristool.eulero.modeling.Activity;
import org.oristool.eulero.modeling.Composite;
import org.oristool.eulero.modeling.Simple;
import org.oristool.eulero.modeling.stochastictime.DeterministicTime;
import org.oristool.rospino.computingNodes.AbstractNode;
import org.oristool.rospino.computingNodes.BidirectionalWeightedGraph;
import org.oristool.rospino.computingNodes.NetworkGraph;
import org.oristool.rospino.computingNodes.RospinoNode;
import org.oristool.rospino.placement.ActivityFixtures;
import org.oristool.rospino.placement.JoinActivityEnricher;
import org.oristool.rospino.placement.Placement;
import org.oristool.rospino.placement.Service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifica con Eulero i tempi di completamento dei quattro casi della mail. */
class PlacementCasesAnalysisTest {
    @Test
    void caso1IlPrefissoIncideSoloSulRamoRemoto() {
        Composite workflow = ActivityFixtures.simpleThenChoice();
        RospinoNode m1 = node(1);
        RospinoNode m2 = node(2);
        var graph = graph(m1, m2);
        graph.addEdge(m1, m2, duration(3));

        // Il ramo locale termina a 1 + 2, quello remoto a 1 + 3 + 2.
        assertCompletionCdf(new Service(workflow), graph, Map.of("a", m1, "b", m2, "c", m1),
                Map.of(3, 0.6, 6, 0.4));
    }

    @Test
    void caso2LaTestaAttendeIlPiuLentoDeiRamiConSuffisso() {
        Composite workflow = ActivityFixtures.parallelThenSimple();
        RospinoNode m1 = node(1);
        RospinoNode m2 = node(2);
        RospinoNode m3 = node(3);
        var graph = graph(m1, m2, m3);
        graph.addEdge(m1, m3, duration(1));
        graph.addEdge(m2, m3, duration(6));

        // Il trasferimento di B diventa il ramo critico: max(4 + 1, 1 + 6) + 2.
        assertCompletionCdf(new Service(workflow), graph, Map.of("a", m1, "b", m2, "c", m3),
                Map.of(9, 1.0));
    }

    @Test
    void caso3OgniRamoXorDeterminaIRitardiDelleDestinazioni() {
        Composite workflow = ActivityFixtures.choiceThenParallel();
        RospinoNode m1 = node(1);
        RospinoNode m2 = node(2);
        RospinoNode m3 = node(3);
        var graph = graph(m1, m2, m3);
        graph.addEdge(m1, m2, duration(2));
        graph.addEdge(m2, m3, duration(3));

        // Da A: 1 + max(2 + 6, 2 + 3 + 1) = 9.
        // Da B: 2 + max(6, 3 + 1) = 8. C può partire mentre il messaggio per E è in viaggio.
        assertCompletionCdf(new Service(workflow), graph, Map.of("a", m1, "b", m2, "c", m2, "e", m3),
                Map.of(8, 0.6, 9, 0.4));
    }

    @Test
    void caso4IlJoinAttendeGliArriviPrimaDiInviareAiRamiSuccessivi() {
        Composite workflow = ActivityFixtures.parallelThenParallel();
        Service service = JoinActivityEnricher.enrich(new Service(workflow));
        Simple join = assertInstanceOf(Simple.class, workflow.activities().get(1));
        RospinoNode m1 = node(1);
        RospinoNode m2 = node(2);
        RospinoNode m3 = node(3);
        RospinoNode m4 = node(4);
        RospinoNode j = node(5);
        var graph = graph(m1, m2, m3, m4, j);
        graph.addEdge(m1, j, duration(1));
        graph.addEdge(m2, j, duration(4));
        graph.addEdge(j, m3, duration(2));
        graph.addEdge(j, m4, duration(4));

        // Arrivi a J: max(2 + 1, 1 + 4). Completamenti dopo J: max(2 + 5, 4 + 1).
        assertCompletionCdf(service, graph, Map.of("a", m1, "b", m2, "c", m3, "e", m4, join.name(), j),
                Map.of(12, 1.0));
    }

    private static void assertCompletionCdf(Service service, BidirectionalWeightedGraph<AbstractNode> graph,
                                            Map<String, AbstractNode> nodesByActivityName,
                                            Map<Integer, Double> probabilityByCompletionTime) {
        Map<Activity, AbstractNode> assignments = new LinkedHashMap<>();
        for (Simple activity : service.getResourcesPerSimple().keySet()) {
            AbstractNode node = nodesByActivityName.get(activity.name());
            assertNotNull(node, () -> "Nodo mancante per " + activity.name());
            assignments.put(activity, node);
        }
        var placed = new Placement(service, assignments, new NetworkGraph(graph)).buildWorkflow();
        int lastCompletion = probabilityByCompletionTime.keySet().stream().mapToInt(Integer::intValue)
                .max().orElseThrow();
        var result = placed.analyze(Integer.toString(lastCompletion + 1), "0.5", "0.000001");
        int initial = result.getRegenerations().indexOf(result.getInitialRegeneration());
        assertTrue(initial >= 0, "Rigenerazione iniziale assente");
        assertEquals(1, result.getColumnStates().size(), "Numero di stati di completamento");

        double cumulative = 0.0;
        for (int time = 0; time <= lastCompletion; time++) {
            cumulative += probabilityByCompletionTime.getOrDefault(time, 0.0);
            // Campiona tra due tempi interi, lontano dai salti della CDF.
            double probability = result.getSolution()[2 * time + 1][initial][0];
            assertEquals(cumulative, probability, 1e-6, "CDF al tempo " + (time + 0.5));
        }
    }

    private static DeterministicTime duration(int time) {
        return new DeterministicTime(BigDecimal.valueOf(time));
    }

    private static RospinoNode node(int id) {
        return new RospinoNode(id, 10);
    }

    private static BidirectionalWeightedGraph<AbstractNode> graph(RospinoNode... nodes) {
        var graph = new BidirectionalWeightedGraph<AbstractNode>();
        for (RospinoNode node : nodes) {
            graph.addNode(node);
        }
        return graph;
    }
}
