package org.oristool.rospino.placement;

import org.junit.jupiter.api.Test;
import org.oristool.eulero.modeling.*;
import org.oristool.eulero.modeling.activitytypes.ActivityEnumType;
import org.oristool.eulero.modeling.stochastictime.UniformTime;
import org.oristool.rospino.computingNodes.*;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Scenari di comunicazione ai confini SEQ descritti nella mail. */
class PlacementCasesTest {
    /**
     * Verifica una sequenza seguita da una scelta XOR: A e C sono sullo
     * stesso nodo, mentre B è su un nodo remoto. Il ritardo viene inserito
     * nel ramo di B e non nel ramo locale di C.
     */
    @Test
    void codaEsclusivaSuUnNodoPrefissaSoloIlRamoRemoto() {
        Simple a = simple("a"), b = simple("b"), c = simple("c");
        Composite choice = ModelFactory.XOR(List.of(0.5, 0.5), b, c);
        Composite root = ModelFactory.sequence(a, choice);
        RospinoNode m1 = node(1), m2 = node(2);
        var graph = graph(m1, m2);
        UniformTime delay = new UniformTime(2, 2);
        graph.addEdge(m1, m2, delay);
        Activity result = placement(root, graph, Map.of(a, m1, b, m2, c, m1)).buildWorkflow();
        Activity resultChoice = result.activities().getLast();
        assertSame(delay, find(result, "a_b_hop1").getPdf());
        assertNull(findOptional(result, "a_c_hop1"));
        assertEquals("b", resultChoice.activities().getFirst().activities().getLast().name());
        assertEquals("c", resultChoice.activities().getLast().name());
    }

    /**
     * Verifica il passaggio da due rami AND a un'attività su un unico nodo.
     * Ogni ramo contiene il proprio trasferimento e l'attività successiva
     * attende il completamento della composizione parallela.
     */
    @Test
    void testaEsclusivaSuUnNodoAttendeITrasferimentiDeiRami() {
        Simple a = simple("a"), b = simple("b"), c = simple("c");
        Composite parallel = ModelFactory.forkJoin(a, b);
        Composite root = ModelFactory.sequence(parallel, c);
        RospinoNode m1 = node(1), m2 = node(2), m3 = node(3);
        var graph = graph(m1, m2, m3);
        UniformTime d1 = new UniformTime(1, 1), d2 = new UniformTime(2, 2);
        graph.addEdge(m1, m3, d1); graph.addEdge(m2, m3, d2);
        Activity result = placement(root, graph, Map.of(a, m1, b, m2, c, m3)).buildWorkflow();
        Activity resultParallel = result.activities().getFirst();
        Simple resultC = find(result, "c");
        Simple h1 = find(result, "a_c_hop1"), h2 = find(result, "b_c_hop1");
        assertSame(d1, h1.getPdf()); assertSame(d2, h2.getPdf());
        assertTrue(contains(resultParallel.activities().get(0), h1));
        assertTrue(contains(resultParallel.activities().get(1), h2));
        assertTrue(resultC.pre().contains(resultParallel));
    }

    /**
     * Verifica una scelta XOR con alternative su nodi diversi seguita da
     * attività parallele. I trasferimenti sono specifici del ramo scelto,
     * il trasferimento locale è assente e le probabilità sono conservate.
     */
    @Test
    void xorDistribuitoMantieneRitardiDipendentiDalRamo() {
        Simple a = simple("a"), b = simple("b"), c = simple("c"), d = simple("d");
        Composite choice = ModelFactory.XOR(List.of(0.4, 0.6), a, b);
        Composite root = ModelFactory.sequence(choice, ModelFactory.forkJoin(c, d));
        RospinoNode m1 = node(1), m2 = node(2), m3 = node(3);
        var graph = graph(m1, m2, m3);
        UniformTime d12 = new UniformTime(1, 1), d23 = new UniformTime(2, 2);
        graph.addEdge(m1, m2, d12);
        graph.addEdge(m2, m3, d23);
        Activity result = placement(root, graph, Map.of(a, m1, b, m2, c, m2, d, m3)).buildWorkflow();
        Composite resultChoice = (Composite) result.activities().getFirst();
        assertSame(d12, find(resultChoice.activities().getFirst(), "a_c_hop1").getPdf());
        assertSame(d12, find(resultChoice.activities().getFirst(), "a_d_hop1").getPdf());
        assertSame(d23, find(resultChoice.activities().getFirst(), "a_d_hop2").getPdf());
        Activity secondBranch = resultChoice.activities().getLast();
        Activity secondFork = secondBranch.activities().getLast();
        Simple localC = assertInstanceOf(Simple.class, secondFork.activities().getFirst());
        Simple copiedD = assertInstanceOf(Simple.class, secondFork.activities().getLast().activities().getLast());
        assertNotSame(c, localC);
        assertNotSame(d, copiedD);
        assertSame(d23, find(secondBranch, "b_" + copiedD.name() + "_hop1").getPdf());
        assertEquals(List.of(0.4, 0.6),
                ((org.oristool.eulero.modeling.activitytypes.XORType) resultChoice.getType()).probs());
    }

    /**
     * Verifica due composizioni AND consecutive con un join esplicito su un
     * nodo designato. I rami iniziali trasferiscono il risultato al join,
     * che precede i trasferimenti verso le attività parallele successive.
     */
    @Test
    void andAndSincronizzaSulNodoDelJoin() {
        Simple a = simple("a"), b = simple("b"), c = simple("c"), d = simple("d");
        Composite root = ModelFactory.sequence(ModelFactory.forkJoin(a, b), ModelFactory.forkJoin(c, d));
        Service service = new JoinActivityEnricher().enrich(new Service(root));
        Simple join = assertInstanceOf(Simple.class, root.activities().get(1));
        RospinoNode m1 = node(1), m2 = node(2), m3 = node(3), m4 = node(4), j = node(5);
        var graph = graph(m1, m2, m3, m4, j);
        UniformTime d1 = new UniformTime(1, 1), d2 = new UniformTime(2, 2);
        UniformTime d3 = new UniformTime(3, 3), d4 = new UniformTime(4, 4);
        graph.addEdge(m1, j, d1);
        graph.addEdge(m2, j, d2);
        graph.addEdge(m3, j, d3);
        graph.addEdge(m4, j, d4);
        Activity result = new Placement(service, Map.of(a, m1, b, m2, c, m3, d, m4, join, j), new NetworkGraph(graph)).buildWorkflow();
        Simple resultJoin = find(result, join.name());
        Simple resultC = find(result, "c"), resultD = find(result, "d");
        Simple aj = find(result, "a_" + resultJoin.name() + "_hop1");
        Simple bj = find(result, "b_" + resultJoin.name() + "_hop1");
        Simple jc = find(result, resultJoin.name() + "_c_hop1");
        Simple jd = find(result, resultJoin.name() + "_d_hop1");
        assertSame(d1, aj.getPdf());
        assertSame(d2, bj.getPdf());
        assertSame(d3, jc.getPdf());
        assertSame(d4, jd.getPdf());
        assertTrue(contains(result.activities().getFirst(), aj));
        assertTrue(contains(result.activities().getFirst(), bj));
        assertTrue(resultJoin.pre().contains(result.activities().getFirst()));
        assertTrue(resultC.pre().contains(jc)); assertTrue(resultD.pre().contains(jd));
        assertEquals(ActivityEnumType.SEQ, result.type());
    }

    private static Simple simple(String name) { return new Simple(name, new UniformTime(1, 1)); }
    private static RospinoNode node(int id) { return new RospinoNode(id, 10); }
    private static BidirectionalWeightedGraph<AbstractNode> graph(AbstractNode... nodes) {
        var graph = new BidirectionalWeightedGraph<AbstractNode>();
        for (var node : nodes) graph.addNode(node);
        return graph;
    }
    private static Placement placement(Composite root, BidirectionalWeightedGraph<AbstractNode> graph,
                                       Map<Activity, AbstractNode> assignments) {
        return new Placement(new Service(root), assignments, new NetworkGraph(graph));
    }
    private static Simple find(Activity root, String name) {
        Simple result = findOptional(root, name);
        assertNotNull(result, "Attività mancante: " + name);
        return result;
    }
    private static boolean contains(Activity root, Activity target) {
        if (root == target) return true;
        return root.activities() != null && root.activities().stream().anyMatch(child -> contains(child, target));
    }
    private static Simple findOptional(Activity root, String name) {
        if (root instanceof Simple simple && name.equals(simple.name())) return simple;
        if (root.activities() != null) for (Activity child : root.activities()) {
            Simple found = findOptional(child, name);
            if (found != null) return found;
        }
        return null;
    }
}
