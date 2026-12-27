package bd.edu.seu.stockflow.inventory.domain;

public record StockKey(long warehouseId,long variantId) implements Comparable<StockKey> {
    @Override
    public int compareTo(StockKey other) {
        int result=Long.compare(warehouseId,other.warehouseId);
        return result!=0?result:Long.compare(variantId,other.variantId);
    }
}
