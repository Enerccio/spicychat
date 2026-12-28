package com.github.enerccio.spicychat.domain.model;

import java.util.List;

/** A chat of a persona in which she fills the categories of her world. */
public interface FillsCategories {

    /** All that was written since the last night, the oldest first. */
    List<CategoryValue> getCategoryValues();

    void setCategoryValues(List<CategoryValue> values);
}
