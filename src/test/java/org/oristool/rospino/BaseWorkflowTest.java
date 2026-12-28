package org.oristool.rospino;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.oristool.eulero.modeling.Activity;
import org.oristool.eulero.modeling.Composite;
import org.oristool.eulero.modeling.Simple;
import org.oristool.eulero.modeling.stochastictime.DeterministicTime;
import org.oristool.eulero.modeling.stochastictime.StochasticTime;
import org.oristool.eulero.modeling.stochastictime.UniformTime;
import org.oristool.models.stpn.TransientSolution;
import org.oristool.rospino.computingNodes.GraphFixtures;
import org.oristool.rospino.computingNodes.NetworkGraph;
import org.oristool.rospino.placement.*;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Random;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Analizza ogni workflow sulle reti e con i builder configurati. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class BaseWorkflowTest {
    private static final double DOMINANCE_TOLERANCE = 1e-6;
    private static final long RANDOM_PLACEMENT_SEED = 42L;

    protected record WorkflowFixture(String name, String distribution,
            Function<Map<String, StochasticTime>, Composite> create,
            Map<String, StochasticTime> times) {
        protected WorkflowFixture {
            times = Map.copyOf(times);
        }

        Composite build() {
            return create.apply(times);
        }
    }
    private record GraphFixture(String name, String label, Supplier<NetworkGraph> create) { }
    private record BuilderFixture(String name, String label, Supplier<PlacementBuilder> create) { }
    private record Scenario(WorkflowFixture workflow, GraphFixture graph, BuilderFixture builder) {
        String id() {
            return "%s-%s-%s-%s".formatted(workflow.name(), workflow.distribution(), graph.name(), builder.name());
        }

        String groupLabel() {
            return "%s (%s) / %s".formatted(workflow.name(), workflow.distribution(), graph.name());
        }

        String label() {
            return groupLabel() + " / " + builder.name();
        }
    }
    private record CompletionTimes(BigDecimal first, BigDecimal full) {
        String toLatex() {
            return first.toPlainString() + "--" + full.toPlainString();
        }
    }

    // graph collega sempre i nodi in catena prima di aggiungere altri archi.
    private static final List<GraphFixture> GRAPHS = List.of(
            new GraphFixture("largeSparseGraph", "Rete grande sparsa", () -> GraphFixtures.graph(20, 19, 4)),
            new GraphFixture("largeDenseGraph", "Rete grande densa", () -> GraphFixtures.graph(20, 100, 4)),
            new GraphFixture("smallConnectedGraph", "Rete piccola connessa", () -> GraphFixtures.graph(5, 8, 8)));
    private static final List<BuilderFixture> BUILDERS = List.of(
            new BuilderFixture("GreedyPlacementBuilder", "Simple", GreedyPlacementBuilder::new),
            new BuilderFixture("RandomPlacementBuilder", "Random",
                    () -> new RandomPlacementBuilder(new Random(RANDOM_PLACEMENT_SEED))));

    private final List<WorkflowFixture> workflows;

    // Le CDF restano in memoria solo finché non termina lo scenario complementare.
    private final Map<Scenario, TransientSolution<?, ?>> pending = new HashMap<>();
    private final Set<Scenario> failed = new HashSet<>();
    private Path runDirectory;

    protected BaseWorkflowTest(List<WorkflowFixture> workflows) {
        this.workflows = List.copyOf(workflows);
    }

    Stream<Arguments> scenarios() {
        return workflows.stream().flatMap(workflow -> GRAPHS.stream()
                .flatMap(graph -> BUILDERS.stream()
                        .map(builder -> Arguments.of(workflow, graph, builder, 500))));
    }

    @BeforeAll
    void createRunDirectory() throws IOException {
        Path cdfRoot = Files.createDirectories(Path.of("target", "cdf"));
        runDirectory = Files.createTempDirectory(cdfRoot, "run-");
        Files.writeString(runDirectory.resolve("pairwise-dominance.csv"),
                "first_scenario,second_scenario,dominance\n");
        System.out.printf("ID esecuzione CDF %s%nRisultati in %s%n",
                runDirectory.getFileName(), runDirectory.toAbsolutePath());
    }

    private synchronized void recordSuccess(Scenario scenario, TransientSolution<?, ?> cdf) {
        try {
            CompletionCdf.writePng(cdf, scenario.label(), runDirectory.resolve(scenario.id() + ".png"));
            int builderIndex = BUILDERS.indexOf(scenario.builder());
            Scenario other = new Scenario(scenario.workflow(), scenario.graph(), BUILDERS.get(1 - builderIndex));
            if (failed.contains(other)) return;

            var otherCdf = pending.remove(other);
            if (otherCdf == null) {
                pending.put(scenario, cdf);
                return;
            }
            Scenario first = builderIndex == 0 ? scenario : other;
            Scenario second = builderIndex == 0 ? other : scenario;
            var firstCdf = builderIndex == 0 ? cdf : otherCdf;
            var secondCdf = builderIndex == 0 ? otherCdf : cdf;
            var dominance = CompletionCdf.compare(firstCdf, secondCdf, DOMINANCE_TOLERANCE);
            Path plot = runDirectory.resolve("pairwise")
                    .resolve(first.id() + "-vs-" + second.builder().name() + ".png");
            CompletionCdf.writeComparisonPng(firstCdf, first.builder().name(), secondCdf,
                    second.builder().name(), first.groupLabel(), plot);
            Files.writeString(runDirectory.resolve("pairwise-dominance.csv"),
                    "%s,%s,%s\n".formatted(first.id(), second.id(), dominance), StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private synchronized void recordFailure(Scenario scenario) {
        failed.add(scenario);
        int builderIndex = BUILDERS.indexOf(scenario.builder());
        pending.remove(new Scenario(scenario.workflow(), scenario.graph(), BUILDERS.get(1 - builderIndex)));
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
    @Execution(ExecutionMode.CONCURRENT)
    void placementAndAnalysis(WorkflowFixture workflow, GraphFixture graph, BuilderFixture builderFixture,
            int timeBound) {
        Scenario key = new Scenario(workflow, graph, builderFixture);
        String scenario = key.label();
        String phase = "preparazione delle fixture";
        try {
            PlacementBuilder builder = builderFixture.create().get();
            Service service = new Service(workflow.build());
            service.getResourcesPerSimple().keySet()
                    .forEach(simple -> service.setResourcesRequired(simple, 2));
            int originalActivities = service.getResourcesPerSimple().size();
            NetworkGraph network = graph.create().get();
            builder.setWorkflow(service);
            builder.setNetworkGraph(network);

            phase = "placement";
            Placement placement = builder.build();
            var placedWorkflow = placement.buildWorkflow();
            int addedActivities = placement.getWorkflow().getResourcesPerSimple().size() - originalActivities;
            long usedNodes = placement.getAssignments().values().stream().distinct().count();
            long emptyNodes = network.getNodes().size() - usedNodes;
            System.out.printf("%s: attività semplici aggiunte=%d, nodi usati=%d, nodi vuoti=%d%n",
                    scenario, addedActivities, usedNodes, emptyNodes);
            placement.getAssignments().forEach((activity, node) ->
                    System.out.printf("  %s -> nodo %d%n", activity.name(), node.getId()));

            phase = "normalizzazione delle durate deterministiche";
            normalizeDeterministicDurations(placedWorkflow);
            phase = "analisi";
            var result = placedWorkflow.analyze(Integer.toString(timeBound), "1", "0.000001");

            phase = "verifica dei risultati";
            int initial = result.getRegenerations().indexOf(result.getInitialRegeneration());
            assertTrue(initial >= 0, "Rigenerazione iniziale assente");
            assertEquals(1, result.getColumnStates().size(), "Numero di stati");
            assertEquals(timeBound + 1, result.getSamplesNumber(), "Numero di campioni");
            double[][][] values = result.getSolution();
            double previous = 0;
            int firstCompletion = -1;
            int fullCompletion = -1;
            for (int i = 0; i < result.getSamplesNumber(); i++) {
                double probability = values[i][initial][0];
                assertTrue(Double.isFinite(probability) && probability >= -1e-8 && probability <= 1 + 1e-8,
                        "Probabilità non valida al campione " + i + ": " + probability);
                assertTrue(probability + 1e-8 >= previous,
                        "CDF decrescente al campione " + i + ": " + previous + " -> " + probability);
                if (firstCompletion < 0 && probability > 1e-8) firstCompletion = i;
                if (fullCompletion < 0 && probability >= 1 - 1e-5) fullCompletion = i;
                previous = probability;
            }
            assertEquals(0.0, values[0][initial][0], 1e-8, "Probabilità di completamento al tempo zero");
            assertEquals(1.0, previous, 1e-5, "Workflow non completato entro l'orizzonte");
            CompletionTimes times = new CompletionTimes(
                    result.getStep().multiply(BigDecimal.valueOf(firstCompletion)),
                    result.getStep().multiply(BigDecimal.valueOf(fullCompletion)));

            phase = "generazione dei grafici e del confronto";
            recordSuccess(key, result);
        } catch (RuntimeException | AssertionError failure) {
            recordFailure(key);
            System.err.printf("%s: fallito durante %s (orizzonte=%d) — %s%n",
                    scenario, phase, timeBound, failure);
            throw failure;
        }
    }

    // Eulero non accetta una uniforme con estremi coincidenti: la stessa durata
    // deterministica viene rappresentata con il tipo specifico, anche per gli hop.
    private static void normalizeDeterministicDurations(Activity activity) {
        if (activity instanceof Simple simple && simple.getPdf() instanceof UniformTime uniform
                && uniform.getEFT().compareTo(uniform.getLFT()) == 0) {
            simple.setPdf(new DeterministicTime(uniform.getEFT()));
        }
        if (activity.activities() != null) {
            activity.activities().forEach(BaseWorkflowTest::normalizeDeterministicDurations);
        }
    }
}