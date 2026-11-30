package edu.cit.dingding.tabletap.floorplan.model;

public enum TableShape {
    ROUND(2),
    SQUARE(4),
    RECTANGLE(6);

    private final int capacity;
    TableShape(int capacity) { this.capacity = capacity; }
    public int capacity() { return capacity; }

    public static TableShape fromCapacity(int capacity) {
        return switch (capacity) {
            case 2 -> ROUND;
            case 6 -> RECTANGLE;
            default -> SQUARE;
        };
    }
}
