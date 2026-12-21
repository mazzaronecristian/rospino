package org.oristool.rospino.placement;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.oristool.eulero.modeling.Composite;
import org.oristool.eulero.modeling.Activity;
import org.oristool.eulero.modeling.Simple;
import org.oristool.eulero.modeling.stochastictime.DeterministicTime;
import org.oristool.eulero.modeling.stochastictime.UniformTime;
import org.oristool.rospino.computingNodes.GraphFixtures;
import org.oristool.rospino.computingNodes.NetworkGraph;

import java.util.List;
import java.util.Random;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Analizza ogni workflow sulle reti e con i builder configurati. */
class ActivityFixturesAnalysisTest {
    private record WorkflowFixture(String name, Supplier<Composite> create) { }
    private record GraphFixture(String name, Supplier<NetworkGraph> create) { }
    private record BuilderFixture(String name, Supplier<PlacementBuilder> create) { }

    static Stream<Arguments> scenarios() {
        List<WorkflowFixture> workflows = List.of(
                new WorkflowFixture("sequence", ActivityFixtures::sequence),
                new WorkflowFixture("choiceThenSequence", ActivityFixtures::choiceThenSequence),
                new WorkflowFixture("choiceWithParallelBranch", ActivityFixtures::choiceWithParallelBranch),
                new WorkflowFixture("parallelSequences", ActivityFixtures::parallelSequences),
                new WorkflowFixture("nestedParallelChoices", ActivityFixtures::nestedParallelChoices),
                new WorkflowFixture("threeParallelBranches", ActivityFixtures::threeParallelBranches),
                new WorkflowFixture("consecutiveParallelStages", ActivityFixtures::consecutiveParallelStages),
                new WorkflowFixture("complexAlternativePaths", ActivityFixtures::complexAlternativePaths));
        // graph collega sempre i nodi in catena prima di aggiungere altri archi.
        List<GraphFixture> graphs = List.of(
                new GraphFixture("largeSparseGraph", () -> GraphFixtures.graph(20, 19, 4)),
                new GraphFixture("largeDenseGraph", () -> GraphFixtures.graph(20, 100, 4)),
                new GraphFixture("smallConnectedGraph", () -> GraphFixtures.graph(5, 8, 8)));
        List<BuilderFixture> builders = List.of(
                new BuilderFixture("SimplePlacementBuilder", SimplePlacementBuilder::new),
                new BuilderFixture("RandomPlacementBuilder", () -> new RandomPlacementBuilder(new Random(42))));
        return workflows.stream().flatMap(workflow -> graphs.stream()
                .flatMap(graph -> builders.stream()
                        .map(builder -> Arguments.of(workflow, graph, builder, 500))));
    }

    /**
     * Esegue placement e analisi per ogni combinazione delle fixture di
     * workflow, delle reti e dei builder. Dopo il placement normalizza le durate
     * deterministiche ed esegue l'analisi fino a {@code timeBound}, con passo 1.
     * Verifica rigenerazione iniziale, numero di stati e campioni, valori di
     * probabilità finiti e ammissibili, monotonia della CDF e completamento
     * entro l'orizzonte con la tolleranza indicata nelle asserzioni.
     *
     * @param workflow fixture che crea una nuova attività per lo scenario
     * @param graph fixture che crea una nuova rete per lo scenario
     * @param builderFixture fixture che crea un nuovo builder per lo scenario
     * @param timeBound orizzonte temporale dell'analisi
     */
    @ParameterizedTest(name = "{0} su {1} con {2}")
    @MethodSource("scenarios")
    void placementAndAnalysis(WorkflowFixture workflow, GraphFixture graph, BuilderFixture builderFixture, int timeBound) {
        PlacementBuilder builder = builderFixture.create().get();
        Service service = new Service(workflow.create().get());
        service.getResourcesPerSimple().keySet()
                .forEach(simple -> service.setResourcesRequired(simple, 2));
        int originalActivities = service.getResourcesPerSimple().size();
        NetworkGraph network = graph.create().get();
        builder.setWorkflow(service);
        builder.setNetworkGraph(network);

        Placement placement = builder.build();
        var placedWorkflow = placement.buildWorkflow();
        int addedActivities = placement.getWorkflow().getResourcesPerSimple().size() - originalActivities;
        long usedNodes = placement.getAssignments().values().stream().distinct().count();
        long emptyNodes = network.getNodes().size() - usedNodes;
        normalizeDeterministicDurations(placedWorkflow);
        var result = placedWorkflow.analyze(Integer.toString(timeBound), "1", "0.000001");

        int initial = result.getRegenerations().indexOf(result.getInitialRegeneration());
        assertTrue(initial >= 0, "Rigenerazione iniziale assente");
        assertEquals(1, result.getColumnStates().size());
        assertEquals(timeBound + 1, result.getSamplesNumber());
        double[][][] values = result.getSolution();
        double previous = 0;
        int firstCompletion = -1;
        int fullCompletion = -1;
        for (int i = 0; i < result.getSamplesNumber(); i++) {
            double probability = values[i][initial][0];
            assertTrue(Double.isFinite(probability) && probability >= -1e-8 && probability <= 1 + 1e-8,
                    "Probabilità non valida al campione " + i + ": " + probability);
            assertTrue(probability + 1e-8 >= previous, "CDF decrescente al campione " + i);
            if (firstCompletion < 0 && probability > 1e-8) firstCompletion = i;
            if (fullCompletion < 0 && probability >= 1 - 1e-5) fullCompletion = i;
            previous = probability;
        }
        assertEquals(0.0, values[0][initial][0], 1e-8);
        assertEquals(1.0, previous, 1e-5, "Workflow non completato entro l'orizzonte");
        System.out.printf("%s / %s / %s: attività semplici aggiunte=%d, nodi usati=%d, nodi vuoti=%d, "
                        + "primo completamento t=%s, completamento certo t=%s, P(T <= %d)=%.6f%n",
                workflow.name(), graph.name(), builderFixture.name(), addedActivities, usedNodes, emptyNodes,
                result.getStep().multiply(java.math.BigDecimal.valueOf(firstCompletion)),
                result.getStep().multiply(java.math.BigDecimal.valueOf(fullCompletion)), timeBound, previous);
        placement.getAssignments().forEach((activity, node) ->
                System.out.printf("  %s -> nodo %d%n", activity.name(), node.getId()));
    }

    // Eulero non accetta una uniforme con estremi coincidenti: la stessa durata
    // deterministica viene rappresentata con il tipo specifico, anche per gli hop.
    private static void normalizeDeterministicDurations(Activity activity) {
        if (activity instanceof Simple simple && simple.getPdf() instanceof UniformTime uniform
                && uniform.getEFT().compareTo(uniform.getLFT()) == 0) {
            simple.setPdf(new DeterministicTime(uniform.getEFT()));
        }
        if (activity.activities() != null) {
            activity.activities().forEach(ActivityFixturesAnalysisTest::normalizeDeterministicDurations);
        }
    }
}
