package com.sport.service.web.models.coach;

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
public class ListCoachResponse extends CatalogPagination {
    private List<CoachResponse> list;
}