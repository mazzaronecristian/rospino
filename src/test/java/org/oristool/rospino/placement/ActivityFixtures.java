package org.oristool.rospino.placement;

import org.oristool.eulero.modeling.Composite;
import org.oristool.eulero.modeling.ModelFactory;
import org.oristool.eulero.modeling.Simple;
import org.oristool.eulero.modeling.stochastictime.DeterministicTime;
import org.oristool.eulero.modeling.stochastictime.StochasticTime;
import org.oristool.eulero.modeling.stochastictime.UniformTime;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Workflow well nested per i test; ogni chiamata crea nuove attività.
 * Negli schemi, {@code (o)} è un posto e {@code [x]} una transizione.
 * AND indica fork/join sincronizzati; XOR indica scelta e ricongiungimento.
 * Gli overload con mappa ricevono una distribuzione per nome di attività.
 * Ogni distribuzione fornita viene copiata. Negli overload con mappa, per i nomi assenti la durata è 1.
 */
public final class ActivityFixtures {
    private ActivityFixtures() { }

    /** Sequenza di tre attività.
     * <pre>
     * (o) -[a]- (o) -[b]- (o) -[c]- (o)
     * </pre>
     */
    public static Composite sequence() {
        return sequence(Map.of());
    }

    public static Composite sequence(Map<String, ? extends StochasticTime> times) {
        return ModelFactory.sequence(simple("a", times), simple("b", times), simple("c", times));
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
        return choiceThenSequence(Map.of());
    }

    public static Composite choiceThenSequence(Map<String, ? extends StochasticTime> times) {
        return ModelFactory.sequence(
                ModelFactory.XOR(List.of(0.4, 0.6), simple("a", times), simple("b", times)),
                simple("c", times));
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
        return parallelSequences(Map.of());
    }

    public static Composite parallelSequences(Map<String, ? extends StochasticTime> times) {
        return ModelFactory.sequence(
                ModelFactory.forkJoin(ModelFactory.sequence(simple("a", times), simple("b", times)), simple("c", times)),
                simple("d", times));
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
        return choiceWithParallelBranch(Map.of());
    }

    public static Composite choiceWithParallelBranch(Map<String, ? extends StochasticTime> times) {
        return ModelFactory.sequence(simple("a", times),
                ModelFactory.XOR(List.of(0.5, 0.5),
                        ModelFactory.forkJoin(simple("b", times), simple("c", times)), simple("d", times)),
                simple("e", times));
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
        return nestedParallelChoices(Map.of());
    }

    public static Composite nestedParallelChoices(Map<String, ? extends StochasticTime> times) {
        Composite first = ModelFactory.sequence(
                ModelFactory.XOR(List.of(0.3, 0.7), simple("b", times), simple("c", times)), simple("d", times));
        Composite second = ModelFactory.sequence(simple("e", times),
                ModelFactory.XOR(List.of(0.5, 0.5), simple("f", times), simple("g", times)));
        return ModelFactory.sequence(simple("a", times), ModelFactory.forkJoin(first, second), simple("h", times));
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
        return threeParallelBranches(Map.of());
    }

    public static Composite threeParallelBranches(Map<String, ? extends StochasticTime> times) {
        Composite first = ModelFactory.XOR(List.of(0.4, 0.6),
                ModelFactory.sequence(simple("b", times), simple("c", times)),
                ModelFactory.forkJoin(simple("d", times), simple("e", times)));
        Composite second = ModelFactory.sequence(simple("f", times),
                ModelFactory.XOR(List.of(0.2, 0.3, 0.5), simple("g", times), simple("h", times), simple("i", times)),
                simple("j", times));
        Composite third = ModelFactory.forkJoin(
                ModelFactory.sequence(simple("k", times), simple("l", times)),
                ModelFactory.sequence(simple("m", times), simple("n", times)));
        return ModelFactory.sequence(simple("a", times), ModelFactory.forkJoin(first, second, third), simple("o", times));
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
        return complexAlternativePaths(Map.of());
    }

    public static Composite complexAlternativePaths(Map<String, ? extends StochasticTime> times) {
        Composite first = ModelFactory.forkJoin(
                ModelFactory.sequence(simple("b", times),
                        ModelFactory.XOR(List.of(0.5, 0.5), simple("c", times), simple("d", times))),
                ModelFactory.sequence(simple("e", times), simple("f", times)));
        Composite second = ModelFactory.sequence(simple("g", times),
                ModelFactory.forkJoin(simple("h", times), simple("i", times)), simple("j", times));
        Composite third = ModelFactory.sequence(
                ModelFactory.XOR(List.of(0.4, 0.6),
                        ModelFactory.sequence(simple("k", times), simple("l", times)),
                        ModelFactory.forkJoin(simple("m", times), simple("n", times))), simple("o", times));
        return ModelFactory.sequence(simple("a", times),
                ModelFactory.XOR(List.of(0.2, 0.3, 0.5), first, second, third), simple("p", times));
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
        return consecutiveParallelStages(Map.of());
    }

    public static Composite consecutiveParallelStages(Map<String, ? extends StochasticTime> times) {
        Composite first = ModelFactory.forkJoin(
                ModelFactory.sequence(simple("b", times), simple("c", times)),
                ModelFactory.XOR(List.of(0.3, 0.7), simple("d", times), simple("e", times)));
        Composite choice = ModelFactory.XOR(List.of(0.5, 0.5),
                ModelFactory.sequence(simple("f", times), simple("g", times)),
                ModelFactory.forkJoin(simple("h", times), simple("i", times)));
        Composite second = ModelFactory.forkJoin(
                ModelFactory.sequence(simple("j", times),
                        ModelFactory.XOR(List.of(0.4, 0.6), simple("k", times), simple("l", times))),
                ModelFactory.sequence(ModelFactory.forkJoin(simple("m", times), simple("n", times)), simple("o", times)));
        return ModelFactory.sequence(simple("a", times), first, choice, second, simple("p", times));
    }

    /** Caso 1 della mail, SEQ(a, XOR(b, c)). */
    public static Composite simpleThenChoice() {
        return simpleThenChoice(Map.of("a", deterministic(1), "b", deterministic(2), "c", deterministic(2)));
    }

    public static Composite simpleThenChoice(Map<String, ? extends StochasticTime> times) {
        return ModelFactory.sequence(simple("a", times),
                ModelFactory.XOR(List.of(0.4, 0.6), simple("b", times), simple("c", times)));
    }

    /** Caso 2 della mail, SEQ(AND(a, b), c). */
    public static Composite parallelThenSimple() {
        return parallelThenSimple(Map.of("a", deterministic(4), "b", deterministic(1), "c", deterministic(2)));
    }

    public static Composite parallelThenSimple(Map<String, ? extends StochasticTime> times) {
        return ModelFactory.sequence(
                ModelFactory.forkJoin(simple("a", times), simple("b", times)), simple("c", times));
    }

    /** Caso 3 della mail, SEQ(XOR(a, b), AND(c, e)). */
    public static Composite choiceThenParallel() {
        return choiceThenParallel(Map.of(
                "a", deterministic(1), "b", deterministic(2), "c", deterministic(6), "e", deterministic(1)));
    }

    public static Composite choiceThenParallel(Map<String, ? extends StochasticTime> times) {
        return ModelFactory.sequence(
                ModelFactory.XOR(List.of(0.4, 0.6), simple("a", times), simple("b", times)),
                ModelFactory.forkJoin(simple("c", times), simple("e", times)));
    }

    /** Caso 4 della mail, SEQ(AND(a, b), AND(c, e)). */
    public static Composite parallelThenParallel() {
        return parallelThenParallel(Map.of(
                "a", deterministic(2), "b", deterministic(1), "c", deterministic(5), "e", deterministic(1)));
    }

    public static Composite parallelThenParallel(Map<String, ? extends StochasticTime> times) {
        return ModelFactory.sequence(
                ModelFactory.forkJoin(simple("a", times), simple("b", times)),
                ModelFactory.forkJoin(simple("c", times), simple("e", times)));
    }

    private static DeterministicTime deterministic(int time) {
        return new DeterministicTime(BigDecimal.valueOf(time));
    }

    private static Simple simple(String name, Map<String, ? extends StochasticTime> times) {
        StochasticTime time = times.get(name);
        return new Simple(name, time == null ? new UniformTime(1, 1) : time.clone());
    }
}
