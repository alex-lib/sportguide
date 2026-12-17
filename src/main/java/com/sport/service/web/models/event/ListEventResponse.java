package com.sport.service.web.models.event;

import com.sport.service.web.models.CatalogPagination;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ListEventResponse extends CatalogPagination {
    private List<EventResponse> list;
}