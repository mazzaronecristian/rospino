package org.oristool.rospino;

import org.oristool.eulero.modeling.stochastictime.TruncatedExponentialTime;
import org.oristool.rospino.placement.ActivityFixtures;

import java.util.List;
import java.util.Map;

class PlacementCasesWorkflowAnalysisTest extends BaseWorkflowTest {
    private static final List<WorkflowFixture> WORKFLOWS = List.of(
            new WorkflowFixture("simpleThenChoice", "truncated-exponential", ActivityFixtures::simpleThenChoice,
                    Map.of(
                            "a", new TruncatedExponentialTime(0.8, 1.2, 0.8),
                            "b", new TruncatedExponentialTime(1.0, 2.0, 1.2),
                            "c", new TruncatedExponentialTime(0.5, 1.5, 1.0))),
            new WorkflowFixture("parallelThenSimple", "truncated-exponential", ActivityFixtures::parallelThenSimple,
                    Map.of(
                            "a", new TruncatedExponentialTime(0.6, 1.2, 1.0),
                            "b", new TruncatedExponentialTime(1.1, 1.8, 0.8),
                            "c", new TruncatedExponentialTime(1.5, 2.3, 0.9))),
            new WorkflowFixture("choiceThenParallel", "truncated-exponential", ActivityFixtures::choiceThenParallel,
                    Map.of(
                            "a", new TruncatedExponentialTime(0.7, 1.3, 1.1),
                            "b", new TruncatedExponentialTime(0.5, 1.1, 0.8),
                            "c", new TruncatedExponentialTime(1.4, 2.1, 0.8),
                            "e", new TruncatedExponentialTime(0.9, 1.6, 1.0))),
            new WorkflowFixture("parallelThenParallel", "truncated-exponential", ActivityFixtures::parallelThenParallel,
                    Map.of(
                            "a", new TruncatedExponentialTime(0.7, 1.1, 0.8),
                            "b", new TruncatedExponentialTime(0.8, 1.3, 0.9),
                            "c", new TruncatedExponentialTime(1.0, 1.6, 0.7),
                            "e", new TruncatedExponentialTime(1.2, 2.1, 0.9))));

    PlacementCasesWorkflowAnalysisTest() {
        super(WORKFLOWS);
    }
}
