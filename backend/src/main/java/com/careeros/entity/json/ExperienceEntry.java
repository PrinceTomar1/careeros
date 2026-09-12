package com.careeros.entity.json;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExperienceEntry {
    private String title;
    private String company;
    private String startDate;
    private String endDate;
    private String description;
    private List<String> technologies;
}
