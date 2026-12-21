package org.oristool.rospino.placement;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.TestInstance;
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

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Analizza ogni workflow sulle reti e con i builder configurati. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ActivityFixturesAnalysisTest {
    private record WorkflowFixture(String name, Supplier<Composite> create) { }
    private record GraphFixture(String name, String label, Supplier<NetworkGraph> create) { }
    private record BuilderFixture(String name, String label, Supplier<PlacementBuilder> create) { }
    private record Scenario(WorkflowFixture workflow, GraphFixture graph, BuilderFixture builder) { }
    private record CompletionTimes(BigDecimal first, BigDecimal full) {
        String toLatex() {
            return first.toPlainString() + "--" + full.toPlainString();
        }
    }

    private static final List<WorkflowFixture> WORKFLOWS = List.of(
            new WorkflowFixture("sequence", ActivityFixtures::sequence),
            new WorkflowFixture("choiceThenSequence", ActivityFixtures::choiceThenSequence),
            new WorkflowFixture("parallelSequences", ActivityFixtures::parallelSequences),
            new WorkflowFixture("choiceWithParallelBranch", ActivityFixtures::choiceWithParallelBranch),
            new WorkflowFixture("nestedParallelChoices", ActivityFixtures::nestedParallelChoices),
            new WorkflowFixture("threeParallelBranches", ActivityFixtures::threeParallelBranches),
            new WorkflowFixture("consecutiveParallelStages", ActivityFixtures::consecutiveParallelStages),
            new WorkflowFixture("complexAlternativePaths", ActivityFixtures::complexAlternativePaths));
    // graph collega sempre i nodi in catena prima di aggiungere altri archi.
    private static final List<GraphFixture> GRAPHS = List.of(
            new GraphFixture("largeSparseGraph", "Rete grande sparsa", () -> GraphFixtures.graph(20, 19, 4)),
            new GraphFixture("largeDenseGraph", "Rete grande densa", () -> GraphFixtures.graph(20, 100, 4)),
            new GraphFixture("smallConnectedGraph", "Rete piccola connessa", () -> GraphFixtures.graph(5, 8, 8)));
    private static final List<BuilderFixture> BUILDERS = List.of(
            new BuilderFixture("SimplePlacementBuilder", "Simple", SimplePlacementBuilder::new),
            new BuilderFixture("RandomPlacementBuilder", "Random", () -> new RandomPlacementBuilder(new Random(42))));

    // Un esito vuoto identifica uno scenario fallito. Una chiave assente indica che non è stato eseguito.
    private final Map<Scenario, Optional<CompletionTimes>> results = new ConcurrentHashMap<>();

    static Stream<Arguments> scenarios() {
        return WORKFLOWS.stream().flatMap(workflow -> GRAPHS.stream()
                .flatMap(graph -> BUILDERS.stream()
                        .map(builder -> Arguments.of(workflow, graph, builder, 500))));
    }

    @AfterAll
    void writeLatexResults() throws IOException {
        StringBuilder table = new StringBuilder("""
                \\begin{table}[htbp]
                    \\centering
                    \\footnotesize %% Rimpicciolisce il testo senza bisogno di pacchetti (usa \\scriptsize se sfora ancora)
                    \\setlength{\\tabcolsep}{3pt} %% Riduce lo spazio vuoto tra le colonne (default è 6pt)
                    \\begin{tabular}{l%s}
                        \\hline
                """.formatted("c".repeat(GRAPHS.size())));
        table.append("        \\textbf{Workflow}");
        GRAPHS.forEach(graph -> table.append(" & \\textbf{").append(graph.label()).append('}'));
        table.append(" \\\\\n");
        String builderLabels = BUILDERS.stream().map(BuilderFixture::label).collect(Collectors.joining(" / "));
        table.append("        ").append((" & " + builderLabels).repeat(GRAPHS.size()))
                .append(" \\\\\n        \\hline\n");
        for (WorkflowFixture workflow : WORKFLOWS) {
            table.append("        ").append(workflow.name());
            for (GraphFixture graph : GRAPHS) {
                String cell = BUILDERS.stream()
                        .map(builder -> latexResult(new Scenario(workflow, graph, builder)))
                        .collect(Collectors.joining(" / "));
                table.append(" & ").append(cell);
            }
            table.append(" \\\\\n");
        }
        table.append("""
                        \\hline
                    \\end{tabular}
                \\end{table}
                """);

        Path report = Path.of("target", "activity-fixtures-analysis.tex");
        Files.createDirectories(report.getParent());
        Files.writeString(report, table);
        System.out.printf("Tabella LaTeX degli scenari: %s%n", report.toAbsolutePath());
    }

    private String latexResult(Scenario scenario) {
        Optional<CompletionTimes> outcome = results.get(scenario);
        if (outcome == null) {
            return "\\emph{Non eseguito}";
        }
        return outcome.map(CompletionTimes::toLatex).orElse("\\emph{Fallito}");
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
        Scenario key = new Scenario(workflow, graph, builderFixture);
        String scenario = "%s / %s / %s".formatted(workflow.name(), graph.name(), builderFixture.name());
        String phase = "preparazione delle fixture";
        try {
            PlacementBuilder builder = builderFixture.create().get();
            Service service = new Service(workflow.create().get());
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
            results.put(key, Optional.of(times));
            System.out.printf("%s: primo completamento t=%s, completamento certo t=%s, P(T <= %d)=%.6f%n",
                    scenario, times.first(), times.full(), timeBound, previous);
        } catch (RuntimeException | AssertionError failure) {
            results.put(key, Optional.empty());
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
            activity.activities().forEach(ActivityFixturesAnalysisTest::normalizeDeterministicDurations);
        }
    }
}
