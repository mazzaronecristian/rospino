package org.oristool.rospino;

import org.oristool.eulero.modeling.stochastictime.TruncatedExponentialTime;
import org.oristool.eulero.modeling.stochastictime.UniformTime;
import org.oristool.rospino.placement.ActivityFixtures;

import java.util.List;
import java.util.Map;

class PlacementEvaluationTest extends BaseWorkflowTest {
    private static final List<WorkflowFixture> WORKFLOWS_UNIFORM = List.of(
            new WorkflowFixture("sequence", "uniform", ActivityFixtures::sequence, Map.of(
                    "a", new UniformTime(0.8, 1.2),
                    "b", new UniformTime(1.0, 2.0),
                    "c", new UniformTime(0.5, 1.5))),
            new WorkflowFixture("choiceThenSequence", "uniform", ActivityFixtures::choiceThenSequence, Map.of(
                    "a", new UniformTime(0.7, 1.4),
                    "b", new UniformTime(1.2, 2.0),
                    "c", new UniformTime(0.9, 1.5))),
            new WorkflowFixture("parallelSequences", "uniform", ActivityFixtures::parallelSequences, Map.of(
                    "a", new UniformTime(0.6, 1.2),
                    "b", new UniformTime(1.1, 1.8),
                    "c", new UniformTime(1.5, 2.3),
                    "d", new UniformTime(0.8, 1.3))),
            new WorkflowFixture("choiceWithParallelBranch", "uniform", ActivityFixtures::choiceWithParallelBranch, Map.of(
                    "a", new UniformTime(0.7, 1.3),
                    "b", new UniformTime(0.5, 1.1),
                    "c", new UniformTime(1.4, 2.1),
                    "d", new UniformTime(1.7, 2.5),
                    "e", new UniformTime(0.9, 1.6))),
            new WorkflowFixture("nestedParallelChoices", "uniform", ActivityFixtures::nestedParallelChoices, Map.of(
                    "a", new UniformTime(0.6, 1.1),
                    "b", new UniformTime(0.8, 1.4),
                    "c", new UniformTime(1.2, 1.9),
                    "d", new UniformTime(0.7, 1.2),
                    "e", new UniformTime(2.0, 2.6),
                    "f", new UniformTime(1.0, 1.6),
                    "g", new UniformTime(1.3, 2.0),
                    "h", new UniformTime(0.9, 1.7))),
            new WorkflowFixture("threeParallelBranches", "uniform", ActivityFixtures::threeParallelBranches, Map.ofEntries(
                    Map.entry("a", new UniformTime(0.5, 0.9)),
                    Map.entry("b", new UniformTime(0.7, 1.1)),
                    Map.entry("c", new UniformTime(0.8, 1.3)),
                    Map.entry("d", new UniformTime(0.9, 1.5)),
                    Map.entry("e", new UniformTime(2.0, 2.5)),
                    Map.entry("f", new UniformTime(12.0, 12.5)),
                    Map.entry("g", new UniformTime(1.0, 1.4)),
                    Map.entry("h", new UniformTime(1.2, 1.7)),
                    Map.entry("i", new UniformTime(1.5, 1.9)),
                    Map.entry("j", new UniformTime(1.1, 1.6)),
                    Map.entry("k", new UniformTime(25.0, 25.5)),
                    Map.entry("l", new UniformTime(1.4, 2.0)),
                    Map.entry("m", new UniformTime(45.0, 45.5)),
                    Map.entry("n", new UniformTime(1.6, 2.1)),
                    Map.entry("o", new UniformTime(0.6, 1.2)))),
            new WorkflowFixture("consecutiveParallelStages", "uniform", ActivityFixtures::consecutiveParallelStages, Map.ofEntries(
                    Map.entry("a", new UniformTime(0.7, 1.1)),
                    Map.entry("b", new UniformTime(0.8, 1.3)),
                    Map.entry("c", new UniformTime(1.0, 1.6)),
                    Map.entry("d", new UniformTime(4.0, 4.5)),
                    Map.entry("e", new UniformTime(4.7, 5.2)),
                    Map.entry("f", new UniformTime(0.9, 1.5)),
                    Map.entry("g", new UniformTime(1.2, 1.8)),
                    Map.entry("h", new UniformTime(0.6, 1.0)),
                    Map.entry("i", new UniformTime(3.0, 3.5)),
                    Map.entry("j", new UniformTime(1.1, 1.7)),
                    Map.entry("k", new UniformTime(1.3, 1.9)),
                    Map.entry("l", new UniformTime(1.5, 2.0)),
                    Map.entry("m", new UniformTime(5.5, 6.0)),
                    Map.entry("n", new UniformTime(12.0, 12.6)),
                    Map.entry("o", new UniformTime(1.7, 2.3)),
                    Map.entry("p", new UniformTime(0.5, 0.9)))),
            new WorkflowFixture("complexAlternativePaths", "uniform", ActivityFixtures::complexAlternativePaths, Map.ofEntries(
                    Map.entry("a", new UniformTime(0.6, 1.0)),
                    Map.entry("b", new UniformTime(0.7, 1.2)),
                    Map.entry("c", new UniformTime(0.9, 1.4)),
                    Map.entry("d", new UniformTime(1.1, 1.7)),
                    Map.entry("e", new UniformTime(3.0, 3.5)),
                    Map.entry("f", new UniformTime(1.3, 1.8)),
                    Map.entry("g", new UniformTime(0.8, 1.3)),
                    Map.entry("h", new UniformTime(1.0, 1.5)),
                    Map.entry("i", new UniformTime(2.5, 3.1)),
                    Map.entry("j", new UniformTime(1.2, 1.6)),
                    Map.entry("k", new UniformTime(1.4, 1.9)),
                    Map.entry("l", new UniformTime(1.6, 2.2)),
                    Map.entry("m", new UniformTime(1.5, 2.0)),
                    Map.entry("n", new UniformTime(3.6, 4.2)),
                    Map.entry("o", new UniformTime(0.5, 0.8)),
                    Map.entry("p", new UniformTime(0.8, 1.1)))));

    // Le chiavi sono i nomi delle Simple nello schema del workflow.
    // Ogni rete e builder riceve una nuova copia delle stesse distribuzioni.
    private static final List<WorkflowFixture> WORKFLOWS = List.of(
            new WorkflowFixture("sequence", "truncated-exponential", ActivityFixtures::sequence, Map.of(
                    "a", new TruncatedExponentialTime(0.8, 1.2, 0.8),
                    "b", new TruncatedExponentialTime(1.0, 2.0, 1.2),
                    "c", new TruncatedExponentialTime(0.5, 1.5, 1.0))),
            new WorkflowFixture("choiceThenSequence", "truncated-exponential", ActivityFixtures::choiceThenSequence, Map.of(
                    "a", new TruncatedExponentialTime(0.7, 1.4, 0.9),
                    "b", new TruncatedExponentialTime(1.2, 2.0, 1.1),
                    "c", new TruncatedExponentialTime(0.9, 1.5, 0.7))),
            new WorkflowFixture("parallelSequences", "truncated-exponential", ActivityFixtures::parallelSequences, Map.of(
                    "a", new TruncatedExponentialTime(0.6, 1.2, 1.0),
                    "b", new TruncatedExponentialTime(1.1, 1.8, 0.8),
                    "c", new TruncatedExponentialTime(1.5, 2.3, 0.9),
                    "d", new TruncatedExponentialTime(0.8, 1.3, 1.1))),
            new WorkflowFixture("choiceWithParallelBranch", "truncated-exponential", ActivityFixtures::choiceWithParallelBranch, Map.of(
                    "a", new TruncatedExponentialTime(0.7, 1.3, 1.0),
                    "b", new TruncatedExponentialTime(0.5, 1.1, 0.8),
                    "c", new TruncatedExponentialTime(1.4, 2.1, 0.9),
                    "d", new TruncatedExponentialTime(1.7, 2.5, 1.1),
                    "e", new TruncatedExponentialTime(0.9, 1.6, 1.0))),
            new WorkflowFixture("nestedParallelChoices", "truncated-exponential", ActivityFixtures::nestedParallelChoices, Map.of(
                    "a", new TruncatedExponentialTime(0.6, 1.1, 0.8),
                    "b", new TruncatedExponentialTime(0.8, 1.4, 0.8),
                    "c", new TruncatedExponentialTime(1.2, 1.9, 0.8),
                    "d", new TruncatedExponentialTime(0.7, 1.2, 0.8),
                    "e", new TruncatedExponentialTime(2.0, 2.6, 0.8),
                    "f", new TruncatedExponentialTime(1.0, 1.6, 0.8),
                    "g", new TruncatedExponentialTime(1.3, 2.0, 0.8),
                    "h", new TruncatedExponentialTime(0.9, 1.7, 0.8))),
            new WorkflowFixture("threeParallelBranches", "truncated-exponential", ActivityFixtures::threeParallelBranches, Map.ofEntries(
                    Map.entry("a", new TruncatedExponentialTime(0.5, 0.9, 0.6)),
                    Map.entry("b", new TruncatedExponentialTime(0.7, 1.1, 0.6)),
                    Map.entry("c", new TruncatedExponentialTime(0.8, 1.3, 0.6)),
                    Map.entry("d", new TruncatedExponentialTime(0.9, 1.5, 0.6)),
                    Map.entry("e", new TruncatedExponentialTime(2.0, 2.5, 0.6)),
                    Map.entry("f", new TruncatedExponentialTime(12.0, 12.5, 0.6)),
                    Map.entry("g", new TruncatedExponentialTime(1.0, 1.4, 0.6)),
                    Map.entry("h", new TruncatedExponentialTime(1.2, 1.7, 0.6)),
                    Map.entry("i", new TruncatedExponentialTime(1.5, 1.9, 0.6)),
                    Map.entry("j", new TruncatedExponentialTime(1.1, 1.6, 0.6)),
                    Map.entry("k", new TruncatedExponentialTime(25.0, 25.5, 0.6)),
                    Map.entry("l", new TruncatedExponentialTime(1.4, 2.0, 0.6)),
                    Map.entry("m", new TruncatedExponentialTime(45.0, 45.5, 0.6)),
                    Map.entry("n", new TruncatedExponentialTime(1.6, 2.1, 0.6)),
                    Map.entry("o", new TruncatedExponentialTime(0.6, 1.2, 0.6)))),
            new WorkflowFixture("consecutiveParallelStages", "truncated-exponential", ActivityFixtures::consecutiveParallelStages, Map.ofEntries(
                    Map.entry("a", new TruncatedExponentialTime(0.7, 1.1, 0.7)),
                    Map.entry("b", new TruncatedExponentialTime(0.8, 1.3, 0.7)),
                    Map.entry("c", new TruncatedExponentialTime(1.0, 1.6, 0.7)),
                    Map.entry("d", new TruncatedExponentialTime(4.0, 4.5, 0.7)),
                    Map.entry("e", new TruncatedExponentialTime(4.7, 5.2, 0.7)),
                    Map.entry("f", new TruncatedExponentialTime(0.9, 1.5, 0.7)),
                    Map.entry("g", new TruncatedExponentialTime(1.2, 1.8, 0.7)),
                    Map.entry("h", new TruncatedExponentialTime(0.6, 1.0, 0.7)),
                    Map.entry("i", new TruncatedExponentialTime(3.0, 3.5, 0.7)),
                    Map.entry("j", new TruncatedExponentialTime(1.1, 1.7, 0.7)),
                    Map.entry("k", new TruncatedExponentialTime(1.3, 1.9, 0.7)),
                    Map.entry("l", new TruncatedExponentialTime(1.5, 2.0, 0.7)),
                    Map.entry("m", new TruncatedExponentialTime(5.5, 6.0, 0.7)),
                    Map.entry("n", new TruncatedExponentialTime(12.0, 12.6, 0.7)),
                    Map.entry("o", new TruncatedExponentialTime(1.7, 2.3, 0.7)),
                    Map.entry("p", new TruncatedExponentialTime(0.5, 0.9, 0.7)))),
            new WorkflowFixture("complexAlternativePaths", "truncated-exponential", ActivityFixtures::complexAlternativePaths, Map.ofEntries(
                    Map.entry("a", new TruncatedExponentialTime(0.6, 1.0, 0.9)),
                    Map.entry("b", new TruncatedExponentialTime(0.7, 1.2, 0.9)),
                    Map.entry("c", new TruncatedExponentialTime(0.9, 1.4, 0.9)),
                    Map.entry("d", new TruncatedExponentialTime(1.1, 1.7, 0.9)),
                    Map.entry("e", new TruncatedExponentialTime(3.0, 3.5, 0.9)),
                    Map.entry("f", new TruncatedExponentialTime(1.3, 1.8, 0.9)),
                    Map.entry("g", new TruncatedExponentialTime(0.8, 1.3, 0.9)),
                    Map.entry("h", new TruncatedExponentialTime(1.0, 1.5, 0.9)),
                    Map.entry("i", new TruncatedExponentialTime(2.5, 3.1, 0.9)),
                    Map.entry("j", new TruncatedExponentialTime(1.2, 1.6, 0.9)),
                    Map.entry("k", new TruncatedExponentialTime(1.4, 1.9, 0.9)),
                    Map.entry("l", new TruncatedExponentialTime(1.6, 2.2, 0.9)),
                    Map.entry("m", new TruncatedExponentialTime(1.5, 2.0, 0.9)),
                    Map.entry("n", new TruncatedExponentialTime(3.6, 4.2, 0.9)),
                    Map.entry("o", new TruncatedExponentialTime(0.5, 0.8, 0.9)),
                    Map.entry("p", new TruncatedExponentialTime(0.8, 1.1, 0.9)))));

    PlacementEvaluationTest() {
        super(WORKFLOWS);
    }
}