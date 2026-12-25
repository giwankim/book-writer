package nightjar.ch08;

import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.StructuredTaskScope.Joiner;
import java.util.concurrent.StructuredTaskScope.Subtask;
import nightjar.common.Quote;

/** Best effort: keep whatever succeeded, skip failures, and accept a timeout. */
final class QuotesSoFar implements Joiner<Quote, List<Quote>, RuntimeException> {
    private final Queue<Quote> arrived = new ConcurrentLinkedQueue<>();

    @Override
    public boolean onComplete(Subtask<Quote> subtask) {
        if (subtask.state() == Subtask.State.SUCCESS) {
            arrived.add(subtask.get());
        }
        return false; // false = don't cancel the scope
    }

    @Override
    public List<Quote> result() {
        return List.copyOf(arrived);
    }

    @Override
    public List<Quote> timeout() {
        return List.copyOf(arrived);
    }
}
