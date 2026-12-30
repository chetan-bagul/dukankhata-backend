
package com.dukanKhataBackend.demo.modules.inventory.dto.response;

import org.springframework.data.domain.Page;

import java.util.List;

public record InventoryPageResponse<T>(

        List<T> content,

        int page,

        int size,

        long totalElements,

        int totalPages,

        boolean first,

        boolean last,

        boolean hasNext,

        boolean hasPrevious

) {

    public InventoryPageResponse {

        content = List.copyOf(content);
    }

    public static <T> InventoryPageResponse<T> from(
            Page<T> page
    ) {

        return new InventoryPageResponse<>(

                page.getContent(),

                page.getNumber(),

                page.getSize(),

                page.getTotalElements(),

                page.getTotalPages(),

                page.isFirst(),

                page.isLast(),

                page.hasNext(),

                page.hasPrevious()
        );
    }
}
