package com.p3.ads.processor.metadata_generator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.p3.ads.beans.input.InputBean;

import java.io.File;

public class InputBeanBuilder {

  public static InputBean fromJsonFile(String filePath) {
    try {
      ObjectMapper mapper = new ObjectMapper();
      return mapper.readValue(new File(filePath), InputBean.class);
    } catch (Exception e) {
      throw new RuntimeException("Failed to parse input JSON file: " + filePath, e);
    }
  }
}
