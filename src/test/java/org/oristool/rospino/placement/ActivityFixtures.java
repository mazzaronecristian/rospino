package org.oristool.rospino.placement;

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

    /** Tre rami paralleli: una scelta tra sequenza e parallelismo, una scelta
     * seguita da una sequenza e un ulteriore fork/join annidato.
     * I blocchi A, B e C sono espansi sotto lo schema principale.
     * <pre>
     * (o)-[a]-(o)-[AND fork]-+-(o)-[A]-(o)-+-[AND join]-(o)-[o]-(o)
     *                        +-(o)-[B]-(o)-+
     *                        +-(o)-[C]-(o)-+
     *
     * A: (o)- XOR -+-(o)-[b]-(o)-[c]-(o)------------------+- XOR -(o)
     *              |             +-(o)-[d]-(o)-+           |
     *              +-(o)-[AND fork]         [AND join]-(o)-+
     *                            +-(o)-[e]-(o)-+
     *
     * B: (o)-[f]-(o)- XOR -+-(o)-[g]-(o)-+- XOR -(o)-[j]-(o)
     *                      +-(o)-[h]-(o)-+
     *                      +-(o)-[i]-(o)-+
     *
     * C: (o)-[AND fork]-+-(o)-[k]-(o)-[l]-(o)-+-[AND join]-(o)
     *                   +-(o)-[m]-(o)-[n]-(o)-+
     *
     * Probabilità XOR: A 0,4/0,6; B 0,2/0,3/0,5.
     * </pre>
     */
    public static Composite threeParallelBranches() {
        Composite first = ModelFactory.XOR(List.of(0.4, 0.6),
                ModelFactory.sequence(simple("b"), simple("c")),
                ModelFactory.forkJoin(simple("d"), simple("e")));
        Composite second = ModelFactory.sequence(simple("f"),
                ModelFactory.XOR(List.of(0.2, 0.3, 0.5), simple("g"), simple("h"), simple("i")),
                simple("j"));
        Composite third = ModelFactory.forkJoin(
                ModelFactory.sequence(simple("k"), simple("l")),
                ModelFactory.sequence(simple("m"), simple("n")));
        return ModelFactory.sequence(simple("a"), ModelFactory.forkJoin(first, second, third), simple("o"));
    }

    /** Una scelta fra tre percorsi complessi, ciascuno con scelte o parallelismi annidati.
     * I blocchi A, B e C sono espansi sotto lo schema principale.
     * <pre>
     * (o)-[a]-(o)- XOR -+-(o)-[A]-(o)-+- XOR -(o)-[p]-(o)
     *                   +-(o)-[B]-(o)-+
     *                   +-(o)-[C]-(o)-+
     *
     * A: (o)-[AND fork]-+-(o)-[b]-(o)- XOR -+-(o)-[c]-(o)-+- XOR -(o)-+-[AND join]-(o)
     *                   |                   +-(o)-[d]-(o)-+           |
     *                   +-(o)-[e]-(o)-[f]-(o)-------------------------+
     *
     * B: (o)-[g]-(o)-[AND fork]-+-(o)-[h]-(o)-+-[AND join]-(o)-[j]-(o)
     *                           +-(o)-[i]-(o)-+
     *
     * C: (o)- XOR -+-(o)-[k]-(o)-[l]-(o)------------------+- XOR -(o)-[o]-(o)
     *              |             +-(o)-[m]-(o)-+           |
     *              +-(o)-[AND fork]         [AND join]-(o)-+
     *                            +-(o)-[n]-(o)-+
     *
     * Probabilità XOR: scelta esterna 0,2/0,3/0,5; A 0,5/0,5; C 0,4/0,6.
     * </pre>
     */
    public static Composite complexAlternativePaths() {
        Composite first = ModelFactory.forkJoin(
                ModelFactory.sequence(simple("b"),
                        ModelFactory.XOR(List.of(0.5, 0.5), simple("c"), simple("d"))),
                ModelFactory.sequence(simple("e"), simple("f")));
        Composite second = ModelFactory.sequence(simple("g"),
                ModelFactory.forkJoin(simple("h"), simple("i")), simple("j"));
        Composite third = ModelFactory.sequence(
                ModelFactory.XOR(List.of(0.4, 0.6),
                        ModelFactory.sequence(simple("k"), simple("l")),
                        ModelFactory.forkJoin(simple("m"), simple("n"))), simple("o"));
        return ModelFactory.sequence(simple("a"),
                ModelFactory.XOR(List.of(0.2, 0.3, 0.5), first, second, third), simple("p"));
    }

    /** Due fasi parallele consecutive, collegate da una scelta fra percorsi composti.
     * I blocchi A, B e C sono espansi sotto lo schema principale.
     * <pre>
     * (o)-[a]-(o)-[A]-(o)-[B]-(o)-[C]-(o)-[p]-(o)
     *
     * A: (o)-[AND fork]-+-(o)-[b]-(o)-[c]-(o)-------------------------+-[AND join]-(o)
     *                   |              +-(o)-[d]-(o)-+                 |
     *                   +-(o)- XOR ----+             +---- XOR -(o)----+
     *                                  +-(o)-[e]-(o)-+
     *
     * B: (o)- XOR -+-(o)-[f]-(o)-[g]-(o)------------------+- XOR -(o)
     *              |             +-(o)-[h]-(o)-+           |
     *              +-(o)-[AND fork]         [AND join]-(o)-+
     *                            +-(o)-[i]-(o)-+
     *
     * C: (o)-[AND fork]-+-(o)-[j]-(o)- XOR -+-(o)-[k]-(o)-+- XOR -(o)-----+-[AND join]-(o)
     *                   |                   +-(o)-[l]-(o)-+               |
     *                   |             +-(o)-[m]-(o)-+                     |
     *                   +-(o)-[AND fork]         [AND join]-(o)-[o]-(o)---+
     *                                 +-(o)-[n]-(o)-+
     *
     * Probabilità XOR: A 0,3/0,7; B 0,5/0,5; C 0,4/0,6.
     * </pre>
     */
    public static Composite consecutiveParallelStages() {
        Composite first = ModelFactory.forkJoin(
                ModelFactory.sequence(simple("b"), simple("c")),
                ModelFactory.XOR(List.of(0.3, 0.7), simple("d"), simple("e")));
        Composite choice = ModelFactory.XOR(List.of(0.5, 0.5),
                ModelFactory.sequence(simple("f"), simple("g")),
                ModelFactory.forkJoin(simple("h"), simple("i")));
        Composite second = ModelFactory.forkJoin(
                ModelFactory.sequence(simple("j"),
                        ModelFactory.XOR(List.of(0.4, 0.6), simple("k"), simple("l"))),
                ModelFactory.sequence(ModelFactory.forkJoin(simple("m"), simple("n")), simple("o")));
        return ModelFactory.sequence(simple("a"), first, choice, second, simple("p"));
    }

    private static Simple simple(String name) {
        return new Simple(name, new UniformTime(1, 1));
    }
}
