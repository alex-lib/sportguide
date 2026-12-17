package com.sport.service.web.models;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

@Getter
@JsonInclude(JsonInclude.Include.NON_NULL)
public abstract class CatalogPagination {
    private Integer page;
    private Integer size;
    private Long totalElements;
    private Integer totalPages;

    public void setPagination(Page<?> result) {
        page = result.getNumber();
        size = result.getSize();
        totalElements = result.getTotalElements();
        totalPages = result.getTotalPages();
    }

    public static PageRequest request(int page, int size, String... order) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Некорректный номер или размер страницы.");
        }
        return PageRequest.of(page, size, order.length == 0 ? Sort.unsorted() : Sort.by(order));
    }
}
