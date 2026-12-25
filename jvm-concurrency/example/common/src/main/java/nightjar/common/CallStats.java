package nightjar.common;

public record CallStats(int started, int completed, int interrupted, int rejected, int maxConcurrent) {}
