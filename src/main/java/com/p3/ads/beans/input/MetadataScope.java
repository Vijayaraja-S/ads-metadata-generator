package com.p3.ads.beans.input;

public enum MetadataScope {
  ALL_SCHEMAS("all"),
  SELECTED_SCHEMAS("selected_schemas"),
  SELECTED_SCHEMAS_AND_TABLES("selected_schemas_and_tables");

  private String value;

  MetadataScope(String value) {}
}
