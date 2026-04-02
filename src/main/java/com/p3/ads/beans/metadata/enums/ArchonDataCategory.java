package com.p3.ads.beans.metadata.enums;

import java.io.Serializable;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Getter
public enum ArchonDataCategory implements Serializable {
  STRING(1.00, "STRING", "String type"),
  NUMBER(2.00, "INTEGER", "Integer Value"),
  DECIMAL(3.00, "DECIMAL", "Decimal Value"),
  BOOLEAN(4.00, "BOOLEAN", "Boolean Value"),
  DATE(5.00, "DATE", "Date type"),
  TIME(5.01, "TIME", "Time type"),
  DATETIME(5.02, "DATE TIME", "Date & Time type"),
  CLOB(6.00, "CLOB", "Character LOB type"),
  BLOB(7.00, "BLOB", "Binary LOB type"),
  FILE_BLOB(7.01, "FILE BLOB", "Download File path String type"),
  SQLXML(6.01, "SQLXML", "sql xml as clob"),
  DOUBLE(3.01, "DOUBLE", "Double Value"),
  ARRAY(8, "ARRAY", "array list"),
  STRUCT(9, "STRUCT", "collection of documents"),
  BIGINT(10, "BIGINT", "BIGINT"),
  INTEGER(11, "INTEGER", "INTEGER"),
  MAP(12, "MAP", "map of documents");
  private final double id;
  private final String description;
  private final String value;

  ArchonDataCategory(double id, String value, String description) {
    this.id = id;
    this.value = value;
    this.description = description;
  }
}
