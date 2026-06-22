package com.jd.gie.content.recall.basic.model;

import com.jd.gie.core.model.ds.DataSet;
import com.jd.gie.core.model.ds.Row;
import lombok.Getter;
import lombok.NonNull;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Getter
public class MatchDocs<T extends SimpleDoc> {

    public static final MatchDocs<SimpleDoc> EMPTY_DOCS = new MatchDocs<>(Collections.emptyList());

    private List<T> data;

    public MatchDocs(@NonNull List<T> dataList) {
        this.data = Objects.requireNonNull(dataList);
    }

    @SafeVarargs
    public MatchDocs(@NonNull T... dataArray) {
        this.data = Arrays.asList(dataArray);
    }

    public MatchDocs<T> setData(List<T> data) {
        this.data = Objects.requireNonNull(data);
        return this;
    }

    public int size() {
        return data.size();
    }

    public static <T extends SimpleDoc> MatchDocs<T> toMatchDocs(List<T> data) {
        return new MatchDocs<>(data);
    }

    public static <T extends SimpleDoc> MatchDocs<T> convertFromDataSet(DataSet<Row> dataSet,
            Function<Row, T> rowConverter) {
        Objects.requireNonNull(dataSet);
        Objects.requireNonNull(rowConverter);
        List<T> list = dataSet.getData().stream().map(rowConverter).collect(Collectors.toList());
        return new MatchDocs<>(list);
    }

}
