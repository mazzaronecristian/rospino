package org.oristool.rospino.placement;

import org.junit.jupiter.api.Test;
import org.oristool.eulero.modeling.Activity;
import org.oristool.eulero.modeling.Composite;
import org.oristool.eulero.modeling.ModelFactory;
import org.oristool.eulero.modeling.Simple;
import org.oristool.eulero.modeling.activitytypes.ActivityEnumType;
import org.oristool.eulero.modeling.stochastictime.UniformTime;
import org.oristool.rospino.computingNodes.AbstractNode;
import org.oristool.rospino.computingNodes.BidirectionalWeightedGraph;
import org.oristool.rospino.computingNodes.NetworkGraph;
import org.oristool.rospino.computingNodes.RospinoNode;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PlacementWorkflow2Test {
    @Test
    void sequenceStructureAddsHopWithoutExplicitPrecondition() {
        Simple a = simple("a"), b = simple("b");
        Composite root = composite("root", a, b);
        root.setEnumType(ActivityEnumType.SEQ);
        RospinoNode first = node(1), second = node(2);
        UniformTime delay = new UniformTime(2, 3);
        var graph = graph(first, second);
        graph.addEdge(first, second, delay);

        Placement placement = placement(root, graph, Map.of(a, first, b, second));
        placement.buildWorkflow();

        Simple hop = hop(root, "a_b_hop1");
        assertSame(delay, hop.getPdf());
        assertEquals(List.of(a, hop, b), root.activities());
        assertEquals(List.of(a), hop.pre());
        assertEquals(List.of(hop), b.pre());
        assertEquals(0, placement.getWorkflow().getResourcesPerSimple().get(hop));
    }

    @Test
    void typedNestedSequenceCompletesAfterItsOutgoingHop() {
        Simple a = simple("a"), b = simple("b"), c = simple("c");
        Composite inner = ModelFactory.sequence(a, b);
        Composite root = ModelFactory.sequence(inner, c);
        RospinoNode first = node(1), second = node(2);
        var graph = graph(first, second);
        graph.addEdge(first, second, new UniformTime(1, 2));

        placement(root, graph, Map.of(a, first, b, first, c, second)).buildWorkflow();

        Simple hop = hop(root, "b_c_hop1");
        assertEquals(List.of(a, b, hop), inner.activities());
        assertEquals(List.of(hop), inner.end().pre());
        assertEquals(List.of(inner), c.pre());
    }

    @Test
    void xorEntryHasSeparateBranchLocalDelays() {
        Simple start = simple("start"), a = simple("a"), b = simple("b");
        Composite xor = composite("choice", a, b);
        xor.setEnumType(ActivityEnumType.XOR);
        Composite root = composite("root", start, xor);
        root.setEnumType(ActivityEnumType.SEQ);
        RospinoNode first = node(1), middle = node(2), last = node(3);
        var graph = graph(first, middle, last);
        graph.addEdge(first, middle, new UniformTime(1, 1));
        graph.addEdge(middle, last, new UniformTime(2, 2));

        placement(root, graph, Map.of(start, first, a, middle, b, last)).buildWorkflow();

        assertEquals(2, xor.activities().size());
        assertSame(a, xor.activities().get(0).activities().getLast());
        assertSame(b, xor.activities().get(1).activities().getLast());
        assertSame(start, hop(root, "start_a_hop1").pre().getFirst());
        assertSame(start, hop(root, "start_b_hop1").pre().getFirst());
        assertSame(a, hop(root, "start_a_hop1").post().getFirst());
        assertEquals(2, xor.activities().get(1).activities().size() - 1);
    }

    @Test
    void adjacentXorsExpandEachCombinationAndKeepProbabilities() {
        Simple a = simple("a"), b = simple("b"), c = simple("c"), d = simple("d");
        Composite firstChoice = ModelFactory.XOR(List.of(0.4, 0.6), a, b);
        Composite secondChoice = ModelFactory.XOR(List.of(0.25, 0.75), c, d);
        Composite root = ModelFactory.sequence(firstChoice, secondChoice);
        RospinoNode n1 = node(1), n2 = node(2), n3 = node(3);
        var graph = graph(n1, n2, n3);
        graph.addEdge(n1, n2, new UniformTime(1, 2));
        graph.addEdge(n2, n3, new UniformTime(2, 3));

        Placement placement = placement(root, graph, Map.of(a, n1, b, n2, c, n2, d, n3));
        placement.buildWorkflow();

        assertEquals(1, root.activities().size());
        assertEquals(List.of(0.4, 0.6), ((org.oristool.eulero.modeling.activitytypes.XORType)
                firstChoice.getType()).probs());
        assertEquals(2, firstChoice.activities().size());
        for (Activity path : firstChoice.activities()) {
            Composite inner = (Composite) path.activities().getLast();
            assertEquals(ActivityEnumType.XOR, inner.type());
            assertEquals(List.of(0.25, 0.75),
                    ((org.oristool.eulero.modeling.activitytypes.XORType) inner.getType()).probs());
            assertEquals(2, inner.activities().size());
        }
        assertSame(firstChoice, placement.buildWorkflow().activities().getFirst());
        assertEquals(4, firstChoice.activities().stream().mapToInt(path ->
                path.activities().getLast().activities().size()).sum());
        assertEquals(1, hop(root, "a_c_hop1").pre().size());
        assertEquals(1, hop(root, "a_d_hop1").pre().size());
        assertSame(hop(root, "a_d_hop1"), hop(root, "a_d_hop2").pre().getFirst());
        Simple copiedD = (Simple) firstChoice.activities().get(1).activities().getLast()
                .activities().get(1).activities().getLast();
        assertEquals(1, hop(root, "b_" + copiedD.name() + "_hop1").pre().size());
        assertSame(n3, placement.getAssignments().get(copiedD));
        assertEquals(1, placement.getWorkflow().getResourcesPerSimple().get(copiedD));
        org.oristool.petrinet.PetriNet pn = new org.oristool.petrinet.PetriNet();
        assertDoesNotThrow(() -> root.buildSTPN(pn, pn.addPlace("input"), pn.addPlace("output"), 0));
    }

    @Test
    void unreachableXorCombinationDoesNotExpandTheTree() {
        Simple a = simple("a"), b = simple("b"), c = simple("c"), d = simple("d");
        Composite first = ModelFactory.XOR(List.of(0.5, 0.5), a, b);
        Composite second = ModelFactory.XOR(List.of(0.5, 0.5), c, d);
        Composite root = ModelFactory.sequence(first, second);
        RospinoNode n1 = node(1), n2 = node(2);
        Placement placement = placement(root, graph(n1, n2), Map.of(a, n1, b, n2, c, n1, d, n2));

        assertThrows(IllegalStateException.class, placement::buildWorkflow);
        assertEquals(List.of(first, second), root.activities());
        assertEquals(List.of(a, b), first.activities());
        assertEquals(List.of(c, d), second.activities());
    }

    @Test
    void andBranchesTransferToTheJoinBeforeTheSuccessor() {
        Simple a = simple("a"), b = simple("b"), end = simple("end");
        Composite parallel = composite("parallel", a, b);
        parallel.setEnumType(ActivityEnumType.AND);
        Composite root = composite("root", parallel, end);
        root.setEnumType(ActivityEnumType.SEQ);
        end.addPrecondition(parallel);
        RospinoNode n1 = node(1), n2 = node(2), n3 = node(3);
        var graph = graph(n1, n2, n3);
        graph.addEdge(n1, n3, new UniformTime(1, 1));
        graph.addEdge(n2, n3, new UniformTime(2, 2));

        placement(root, graph, Map.of(a, n1, b, n2, end, n3)).buildWorkflow();

        assertEquals(2, parallel.activities().size());
        assertSame(a, parallel.activities().getFirst().activities().getFirst());
        assertSame(b, parallel.activities().getLast().activities().getFirst());
        assertEquals(List.of(hop(root, "a_end_hop1"), hop(root, "b_end_hop1")),
                end.pre().stream().filter(x -> x instanceof Simple && x.name().contains("_hop")).toList());
    }

    @Test
    void selectedXorBranchForksIndependentTransfersAndActivities() {
        Simple a = simple("a"), b = simple("b"), c = simple("c"), d = simple("d");
        Composite choice = ModelFactory.XOR(List.of(0.5, 0.5), a, b);
        Composite parallel = ModelFactory.forkJoin(c, d);
        Composite root = ModelFactory.sequence(choice, parallel);
        RospinoNode n1 = node(1), n2 = node(2), n3 = node(3);
        var graph = graph(n1, n2, n3);
        graph.addEdge(n1, n2, new UniformTime(1, 2));
        graph.addEdge(n2, n3, new UniformTime(2, 3));

        placement(root, graph, Map.of(a, n1, b, n2, c, n2, d, n3)).buildWorkflow();

        Composite selectedBranch = (Composite) choice.activities().getFirst();
        assertEquals(ActivityEnumType.SEQ, selectedBranch.type());
        assertEquals(2, selectedBranch.activities().size());
        Composite transfers = (Composite) selectedBranch.activities().getLast();
        assertEquals(ActivityEnumType.AND, transfers.type());
        assertEquals(2, transfers.activities().size());
        assertEquals(List.of(transfers), selectedBranch.end().pre());
        assertEquals(List.of(hop(root, "a_c_hop1"), c), transfers.activities().getFirst().activities());
        assertEquals(List.of(hop(root, "a_d_hop1"), hop(root, "a_d_hop2"), d),
                transfers.activities().getLast().activities());
        assertEquals(List.of(choice), root.activities());
        assertSame(parallel, transfers);
        org.oristool.petrinet.PetriNet pn = new org.oristool.petrinet.PetriNet();
        assertDoesNotThrow(() -> root.buildSTPN(pn, pn.addPlace("input"), pn.addPlace("output"), 0));
    }

    @Test
    void simpleToSimpleUsesEveryWeightAndIsIdempotent() {
        Simple a = simple("a"), b = simple("b");
        b.addPrecondition(a);
        Composite root = composite("root", a, b);
        RospinoNode n1 = node(1), n2 = node(2), n3 = node(3);
        UniformTime w1 = new UniformTime(1, 2), w2 = new UniformTime(3, 4);
        var graph = graph(n1, n2, n3);
        graph.addEdge(n1, n2, w1); graph.addEdge(n2, n3, w2);
        Placement p = placement(root, graph, Map.of(a, n1, b, n3));
        assertSame(root, p.buildWorkflow());
        Simple h1 = (Simple) root.activities().get(2), h2 = (Simple) root.activities().get(3);
        assertSame(w1, h1.getPdf()); assertSame(w2, h2.getPdf());
        assertEquals(List.of(a), h1.pre()); assertEquals(List.of(h2), h1.post());
        assertEquals(List.of(h1), h2.pre()); assertEquals(List.of(b), h2.post());
        assertEquals(List.of(h2), b.pre()); assertEquals(List.of(h1), a.post());
        p.buildWorkflow(); assertEquals(4, root.activities().size());
    }

    @Test
    void mixedCompositeDependenciesUseOnlyEntryAndExitSimples() {
        Simple start = simple("start"), entry = simple("entry"), exit = simple("exit"), end = simple("end");
        exit.addPrecondition(entry);
        Composite group = composite("group", entry, exit);
        group.addPrecondition(start); end.addPrecondition(group);
        Composite root = composite("root", start, group, end);
        RospinoNode n1 = node(1), n2 = node(2);
        var graph = graph(n1, n2); graph.addEdge(n1, n2, new UniformTime(1, 1));
        placement(root, graph, Map.of(start, n1, entry, n2, exit, n2, end, n1)).buildWorkflow();
        Simple firstHop = hop(root, "start_entry_hop1"), lastHop = hop(root, "exit_end_hop1");
        assertEquals(List.of(start), firstHop.pre()); assertEquals(List.of(entry), firstHop.post());
        assertEquals(List.of(exit), lastHop.pre()); assertEquals(List.of(end), lastHop.post());
        assertEquals(List.of(firstHop), entry.pre());
        assertEquals(List.of(entry), exit.pre());
        assertEquals(List.of(lastHop), end.pre());
        assertTrue(group.pre().isEmpty()); assertTrue(group.post().isEmpty());
    }

    @Test
    void compositeToCompositePreservesEdgeAndRoutesEachExitToEachEntry() {
        Simple a = simple("a"), b = simple("b"), c = simple("c"), d = simple("d"), e = simple("e");
        b.addPrecondition(a); c.addPrecondition(a); e.addPrecondition(d);
        Composite left = composite("left", a, b, c), right = composite("right", d, e);
        right.addPrecondition(left);
        Composite root = composite("root", left, right);
        RospinoNode n1 = node(1), n2 = node(2), n3 = node(3);
        var graph = graph(n1, n2, n3);
        UniformTime w1 = new UniformTime(1, 1), w2 = new UniformTime(2, 2);
        graph.addEdge(n1, n2, w1); graph.addEdge(n2, n3, w2);
        placement(root, graph, Map.of(a, n1, b, n1, c, n2, d, n3, e, n3)).buildWorkflow();
        assertEquals(List.of(left), right.pre()); assertEquals(List.of(right), left.post());
        Simple bh1 = hop(root, "b_d_hop1"), bh2 = hop(root, "b_d_hop2"), ch1 = hop(root, "c_d_hop1");
        assertSame(w1, bh1.getPdf()); assertSame(w2, bh2.getPdf()); assertSame(w2, ch1.getPdf());
        assertEquals(List.of(bh1), b.post()); assertEquals(List.of(ch1), c.post());
        assertEquals(List.of(bh2), bh1.post());
        assertEquals(List.of(d), bh2.post()); assertEquals(List.of(d), ch1.post());
        assertTrue(d.pre().containsAll(List.of(bh2, ch1)));
        assertEquals(List.of(d), e.pre());
        assertEquals(3, root.activities().size());
        assertTrue(left.activities().contains(bh1));
        assertTrue(left.activities().contains(ch1));
    }

    @Test
    void compositeBranchesHaveTheirOwnOutgoingRoutes() {
        for (var type : List.of(org.oristool.eulero.modeling.activitytypes.ActivityEnumType.AND,
                                org.oristool.eulero.modeling.activitytypes.ActivityEnumType.XOR)) {
            Simple a = simple("a"), b = simple("b"), c = simple("c"), end = simple("end");
            b.addPrecondition(a);
            Composite sequence = composite("sequence", a, b);
            sequence.setEnumType(org.oristool.eulero.modeling.activitytypes.ActivityEnumType.SEQ);
            Composite branches = composite("branches", sequence, c);
            branches.setEnumType(type);
            end.addPrecondition(branches);
            Composite root = composite("root", branches, end);
            root.setEnumType(ActivityEnumType.SEQ);
            RospinoNode n1 = node(1), n2 = node(2), n3 = node(3);
            var graph = graph(n1, n2, n3);
            UniformTime w1 = new UniformTime(1, 1), w2 = new UniformTime(2, 2);
            graph.addEdge(n1, n2, w1); graph.addEdge(n2, n3, w2);
            Activity activity = placement(root, graph, Map.of(a, n1, b, n1, c, n2, end, n3)).buildWorkflow();
            Simple bh1 = hop(root, "b_end_hop1"), bh2 = hop(root, "b_end_hop2");
            Simple ch1 = hop(root, "c_end_hop1");
            assertEquals(List.of(bh1), b.post(), type.toString());
            assertEquals(List.of(ch1), c.post(), type.toString());
            assertEquals(List.of(b), bh1.pre()); assertEquals(List.of(bh2), bh1.post());
            assertEquals(List.of(bh1), bh2.pre());
            assertEquals(List.of(c), ch1.pre());
            if (type == ActivityEnumType.XOR) {
                assertTrue(bh2.post().isEmpty()); assertTrue(ch1.post().isEmpty());
                assertEquals(List.of(branches), end.pre());
            } else {
                assertEquals(List.of(end), bh2.post()); assertEquals(List.of(end), ch1.post());
                assertTrue(end.pre().containsAll(List.of(bh2, ch1)));
            }
            assertSame(w1, bh1.getPdf()); assertSame(w2, bh2.getPdf()); assertSame(w2, ch1.getPdf());
            assertEquals(List.of(b), a.post());
        }
    }

    @Test
    void xorBranchesRouteToSuccessorWhileCompositeRemainsItsPrecondition() {
        Simple a = simple("A"), b = simple("B"), c = simple("C");
        Composite xor = composite("XOR", a, b);
        xor.setEnumType(org.oristool.eulero.modeling.activitytypes.ActivityEnumType.XOR);
        c.addPrecondition(xor);
        Composite root = composite("root", xor, c);
        RospinoNode first = node(1), middle = node(2), destination = node(3);
        UniformTime firstWeight = new UniformTime(1, 1);
        UniformTime secondWeight = new UniformTime(2, 2);
        var graph = graph(first, middle, destination);
        graph.addEdge(first, middle, firstWeight);
        graph.addEdge(middle, destination, secondWeight);

        placement(root, graph, Map.of(a, first, b, middle, c, destination)).buildWorkflow();

        Simple aHop1 = hop(root, "A_C_hop1");
        Simple aHop2 = hop(root, "A_C_hop2");
        Simple bHop1 = hop(root, "B_C_hop1");
        assertEquals(List.of(aHop1), a.post());
        assertEquals(List.of(a), aHop1.pre());
        assertEquals(List.of(aHop2), aHop1.post());
        assertEquals(List.of(aHop1), aHop2.pre());
        assertEquals(List.of(bHop1), b.post());
        assertEquals(List.of(b), bHop1.pre());
        assertSame(firstWeight, aHop1.getPdf());
        assertSame(secondWeight, aHop2.getPdf());
        assertSame(secondWeight, bHop1.getPdf());
        assertEquals(List.of(xor), c.pre());
        assertEquals(List.of(c), xor.post());
    }

    @Test
    void missingPathDoesNotPartiallyModifyWorkflow() {
        Simple a = simple("a"), b = simple("b"), c = simple("c");
        b.addPrecondition(a); c.addPrecondition(b);
        Composite root = composite("root", a, b, c);
        RospinoNode n1 = node(1), n2 = node(2), n3 = node(3);
        var graph = graph(n1, n2, n3); graph.addEdge(n1, n2, new UniformTime(1, 1));
        assertThrows(IllegalStateException.class, () -> placement(root, graph, Map.of(a, n1, b, n2, c, n3)).buildWorkflow());
        assertEquals(List.of(a, b, c), root.activities());
        assertEquals(List.of(a), b.pre()); assertEquals(List.of(b), c.pre());
    }

    private static Simple hop(Composite c, String name) {
        return findHop(c, name);
    }
    private static Simple findHop(Activity activity, String name) {
        if (name.equals(activity.name())) return (Simple) activity;
        if (activity.activities() != null) for (Activity child : activity.activities()) {
            try { return findHop(child, name); } catch (java.util.NoSuchElementException ignored) { }
        }
        throw new java.util.NoSuchElementException(name);
    }
    private static Simple simple(String name) { return new Simple(name, new UniformTime(1, 2)); }
    private static Composite composite(String name, Activity... children) {
        Composite c = new Composite(); c.setName(name); c.setActivities(List.of(children)); return c;
    }
    private static RospinoNode node(int id) { return new RospinoNode(id, 10); }
    private static BidirectionalWeightedGraph<AbstractNode> graph(AbstractNode... nodes) {
        var graph = new BidirectionalWeightedGraph<AbstractNode>();
        for (AbstractNode node : nodes) graph.addNode(node);
        return graph;
    }
    private static Placement placement(Composite root, BidirectionalWeightedGraph<AbstractNode> graph,
                                       Map<Activity, AbstractNode> assignments) {
        return new Placement(new Service(root), assignments, new NetworkGraph(graph));
    }
}
