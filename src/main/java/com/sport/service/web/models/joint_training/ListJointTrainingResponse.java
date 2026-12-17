package com.sport.service.web.models.joint_training;

import com.sport.service.web.models.CatalogPagination;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ListJointTrainingResponse extends CatalogPagination {
    private List<JointTrainingResponse> list;
}