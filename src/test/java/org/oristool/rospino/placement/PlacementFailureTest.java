package org.oristool.rospino.placement;

import org.junit.jupiter.api.Test;
import org.oristool.eulero.modeling.Simple;
import org.oristool.rospino.computingNodes.AbstractNode;
import org.oristool.rospino.computingNodes.GraphFixtures;
import org.oristool.rospino.computingNodes.NetworkGraph;

import static org.junit.jupiter.api.Assertions.*;

/** Test dei casi di fallimento del placement. */
class PlacementFailureTest {
    /**
     * Verifica il rifiuto di una singola attività troppo grande per ogni nodo.
     * La sequenza {@code a -> b -> c} richiede rispettivamente 1, 1 e 3 core;
     * i due nodi collegati ne hanno 2 ciascuno. Anche se la capacità totale
     * iniziale basterebbe per {@code c}, nessun nodo può ospitarla da solo.
     * Il test controlla l'eccezione e che il fallimento non riservi core.
     */
    @Test
    void placementImpossibleWhenActivityRequiresMoreCoresThanAnyNode() {
        Service service = new Service(ActivityFixtures.sequence());
        Simple last = service.getResourcesPerSimple().keySet().stream()
                .filter(simple -> simple.name().equals("c"))
                .findFirst().orElseThrow();
        service.setResourcesRequired(last, 3);

        NetworkGraph graph = GraphFixtures.graph(2, new int[][]{{1, 2}}, 2, 2);
        SimplePlacementBuilder builder = new SimplePlacementBuilder();
        builder.setWorkflow(service);
        builder.setNetworkGraph(graph);

        IllegalStateException error = assertThrows(IllegalStateException.class, builder::build);
        assertTrue(error.getMessage().contains("c"));
        graph.getNodes().forEach(node -> assertEquals(2.0, node.getAvailableCores()));
    }

    /**
     * Verifica il fallimento per capacità complessiva insufficiente: le tre
     * attività della sequenza richiedono 2 core ciascuna, mentre i due nodi
     * collegati ne offrono 2 ciascuno. Dopo le prime due assegnazioni non c'è
     * spazio per {@code c}; il test verifica l'eccezione e i core non modificati.
     */
    @Test
    void placementImpossibleWhenTotalCapacityIsInsufficient() {
        Service service = sequenceWithRequirements(2, 2, 2);
        NetworkGraph graph = GraphFixtures.graph(2, new int[][]{{1, 2}}, 2, 2);

        assertPlacementFailsWithoutReservingCores(service, graph, "c");
    }

    /**
     * Verifica un placement impossibile per frammentazione. Le tre attività
     * richiedono 2 core ciascuna e i due nodi ne offrono 3 ciascuno: i 6 core
     * totali corrispondono alla domanda, ma un nodo non può ospitare due
     * attività. {@code c} resta senza collocazione e nessuna risorsa è riservata.
     */
    @Test
    void placementImpossibleWhenCapacityIsFragmented() {
        Service service = sequenceWithRequirements(2, 2, 2);
        NetworkGraph graph = GraphFixtures.graph(2, new int[][]{{1, 2}}, 3, 3);

        assertPlacementFailsWithoutReservingCores(service, graph, "c");
    }

    /**
     * Verifica la frammentazione su un workflow con parallelismo e scelte
     * annidate, distribuito su una rete connessa di sei nodi e sei collegamenti.
     * Le otto {@link Simple} originali richiedono 2 core ciascuna; ogni nodo ne
     * offre 3. I 18 core complessivi superano i 16 richiesti dalle attività
     * originali, ma ogni nodo ne può ospitare al massimo una. Il builder può
     * inoltre introdurre join; queste non rendono possibile l'assegnazione.
     * Si verifica il fallimento e l'assenza di riserve permanenti sui nodi.
     * Il modello riserva risorse per tutte le attività, anche per rami alternativi.
     */
    @Test
    void nestedWorkflowCannotFitOnSixFragmentedNodes() {
        Service service = new Service(ActivityFixtures.nestedParallelChoices());
        assertEquals(8, service.getResourcesPerSimple().size());
        service.getResourcesPerSimple().keySet()
                .forEach(simple -> service.setResourcesRequired(simple, 2));

        NetworkGraph graph = GraphFixtures.graph(6, new int[][]{
                {1, 2}, {1, 3}, {2, 4}, {3, 5}, {5, 6}, {4, 6}
        }, 3, 3, 3, 3, 3, 3);
        var initialCores = graph.getNodes().stream()
                .collect(java.util.stream.Collectors.toMap(node -> node, AbstractNode::getAvailableCores));
        SimplePlacementBuilder builder = new SimplePlacementBuilder();
        builder.setWorkflow(service);
        builder.setNetworkGraph(graph);

        assertThrows(IllegalStateException.class, builder::build);
        graph.getNodes().forEach(node -> assertEquals(initialCores.get(node), node.getAvailableCores()));
    }

    /**
     * Mostra un limite della scelta greedy, non un'impossibilità intrinseca.
     * La sequenza richiede 2, 2 e 3 core; i nodi collegati offrono 3 e 4 core,
     * nell'ordine. Il builder assegna {@code a} al primo nodo e {@code b} al
     * secondo, lasciando rispettivamente 1 e 2 core: {@code c} non entra.
     * Esiste però una soluzione con {@code a} e {@code b} sul secondo nodo e
     * {@code c} sul primo. Si controllano l'eccezione e le risorse non modificate.
     */
    @Test
    void placementFailsWhenGreedyChoicesLeaveNoRoomDespiteFeasibleAssignment() {
        Service service = sequenceWithRequirements(2, 2, 3);
        NetworkGraph graph = GraphFixtures.graph(2, new int[][]{{1, 2}}, 3, 4);

        assertPlacementFailsWithoutReservingCores(service, graph, "c");
    }

    /**
     * Verifica che la capacità libera non sia utilizzabile se non esiste un
     * percorso dal predecessore. I due nodi da 2 core sono disconnessi e
     * {@code a} occupa il primo; {@code b}, che richiede anch'essa 2 core, non
     * può essere collocata sul secondo nonostante abbia capacità sufficiente.
     * Il test verifica il fallimento su {@code b} e i core non modificati.
     */
    @Test
    void placementImpossibleWhenFreeCapacityIsInDisconnectedComponent() {
        Service service = sequenceWithRequirements(2, 2, 0);
        NetworkGraph graph = GraphFixtures.graph(2, new int[][]{}, 2, 2);

        assertPlacementFailsWithoutReservingCores(service, graph, "b");
    }

    private static Service sequenceWithRequirements(int a, int b, int c) {
        Service service = new Service(ActivityFixtures.sequence());
        for (Simple simple : service.getResourcesPerSimple().keySet()) {
            int demand = switch (simple.name()) {
                case "a" -> a;
                case "b" -> b;
                case "c" -> c;
                default -> throw new AssertionError("Attività inattesa: " + simple.name());
            };
            service.setResourcesRequired(simple, demand);
        }
        return service;
    }

    private static void assertPlacementFailsWithoutReservingCores(Service service, NetworkGraph graph,
                                                                  String failingActivity) {
        var initialCores = graph.getNodes().stream()
                .collect(java.util.stream.Collectors.toMap(node -> node, node -> node.getAvailableCores()));
        SimplePlacementBuilder builder = new SimplePlacementBuilder();
        builder.setWorkflow(service);
        builder.setNetworkGraph(graph);

        IllegalStateException error = assertThrows(IllegalStateException.class, builder::build);
        assertTrue(error.getMessage().contains("Simple: " + failingActivity));
        graph.getNodes().forEach(node -> assertEquals(initialCores.get(node), node.getAvailableCores()));
    }

}
