package com.jd.gie.content.recall.basic.operator.utils.vearch;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class InsertEmbeddingConfig {

    private String dbname;

    private String spaceName;

    private String vearchDocBuilder;

}
