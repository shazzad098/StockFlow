package bd.edu.seu.stockflow.platform.web;

import java.util.List;

public record PageResponse<T>(List<T> items, int page, int size, long totalElements, long totalPages) {
    public record Window(int page, int size) {
        public Window {
            if (page < 0 || size < 1 || size > 100) throw invalidFilter();
        }

        public long offset() {
            return (long) page * size;
        }

        public <T> PageResponse<T> of(List<T> items, long total) {
            return new PageResponse<>(List.copyOf(items),page,size,total,total == 0 ? 0 : 1 + (total-1)/size);
        }

        public static Rejection invalidFilter() {
            return new Rejection(400,"INVALID_FILTER","Check filters and page size (1–100).");
        }
    }
}
