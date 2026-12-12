package org.oristool.rospino2.placement;

import org.oristool.eulero.modeling.Composite;
import org.oristool.eulero.modeling.ModelFactory;
import org.oristool.eulero.modeling.Simple;
import org.oristool.eulero.modeling.stochastictime.UniformTime;

import java.util.List;

/** Workflow well nested per i test; ogni chiamata crea nuove attività.
 * Negli schemi, {@code (o)} è un posto e {@code [x]} una transizione.
 * AND indica fork/join sincronizzati; XOR indica scelta e ricongiungimento.
 */
public final class ActivityFixtures {
    private ActivityFixtures() { }

    /** Sequenza di tre attività.
     * <pre>
     * (o) -[a]- (o) -[b]- (o) -[c]- (o)
     * </pre>
     */
    public static Composite sequence() {
        return ModelFactory.sequence(simple("a"), simple("b"), simple("c"));
    }

    /** Scelta esclusiva seguita da un'attività comune.
     * <pre>
     *             +-[a]-(o)-+
     * (o) - XOR --+         +-- XOR - (o) -[c]- (o)
     *             +-[b]-(o)-+
     * </pre>
     * Le alternative hanno probabilità rispettivamente 0,4 e 0,6.
     */
    public static Composite choiceThenSequence() {
        return ModelFactory.sequence(
                ModelFactory.XOR(List.of(0.4, 0.6), simple("a"), simple("b")),
                simple("c"));
    }

    /** Due rami paralleli, uno dei quali contiene una sequenza.
     * <pre>
     *                  (o)-[a]-(o)-[b]-(o)
     *                 /                   \
     * (o)-[AND fork]-+                     +-[AND join]-(o)-[d]-(o)
     *                 \                   /
     *                  (o)-[c]---------(o)
     * </pre>
     */
    public static Composite parallelSequences() {
        return ModelFactory.sequence(
                ModelFactory.forkJoin(ModelFactory.sequence(simple("a"), simple("b")), simple("c")),
                simple("d"));
    }

    /** Una scelta contiene una composizione parallela in uno dei rami.
     * <pre>
     *                    (o)-[b]-(o)
     *                   /           \
     *          +-[AND fork]       [AND join]-+
     *          |        \           /         |
     *          |         (o)-[c]-(o)          |
     * (o)-[a]-(o)- XOR                       XOR -(o)-[e]-(o)
     *          |                               |
     *          +-----------[d]-(o)-------------+
     * </pre>
     * I due rami XOR hanno probabilità 0,5.
     */
    public static Composite choiceWithParallelBranch() {
        return ModelFactory.sequence(simple("a"),
                ModelFactory.XOR(List.of(0.5, 0.5),
                        ModelFactory.forkJoin(simple("b"), simple("c")), simple("d")),
                simple("e"));
    }

    /** Due rami paralleli contengono ciascuno una scelta o una sequenza.
     * <pre>
     *                      +-[b]-(o)-+
     *              (o)- XOR           XOR -(o)-[d]-(o)
     *             /        +-[c]-(o)-+                 \
     * (o)-[a]-(o)-[AND fork]                         [AND join]-(o)-[h]-(o)
     *             \                                    /
     *              (o)-[e]-(o)- XOR -+-[f]-(o)-+- XOR -(o)
     *                                +-[g]-(o)-+
     * </pre>
     * Le probabilità delle scelte sono 0,3/0,7 e 0,5/0,5.
     */
    public static Composite nestedParallelChoices() {
        Composite first = ModelFactory.sequence(
                ModelFactory.XOR(List.of(0.3, 0.7), simple("b"), simple("c")), simple("d"));
        Composite second = ModelFactory.sequence(simple("e"),
                ModelFactory.XOR(List.of(0.5, 0.5), simple("f"), simple("g")));
        return ModelFactory.sequence(simple("a"), ModelFactory.forkJoin(first, second), simple("h"));
    }

    private static Simple simple(String name) {
        return new Simple(name, new UniformTime(1, 1));
    }
}
