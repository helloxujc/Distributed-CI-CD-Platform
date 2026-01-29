package edu.northeastern.cs7580.cicd.validators;

import java.nio.file.Path;
import java.util.Map;

import org.springframework.stereotype.Component;

import edu.northeastern.cs7580.cicd.exceptions.ValidationException;

@Component
public class YamlValidator {

  public void validateBasicStructure(Path filePath, Map<String, Object> yamlData) {
    if (!yamlData.containsKey("pipeline")) {
      throw new ValidationException(
          filePath + ":0:0: ERROR, Missing required 'pipeline' section"
      );
    }

    Object pipelineObj = yamlData.get("pipeline");
    if (!(pipelineObj instanceof Map)) {
      throw new ValidationException(
          filePath + ":0:0: ERROR, 'pipeline' must be a map/object"
      );
    }

    Map<String, Object> pipeline = (Map<String, Object>) pipelineObj;

    if (!pipeline.containsKey("name")) {
      throw new ValidationException(
          filePath + ":0:0: ERROR, Missing required 'pipeline.name'"
      );
    }

    Object nameObj = pipeline.get("name");
    if (nameObj == null) {
      throw new ValidationException(
          filePath + ":0:0: ERROR, wrong type of value given for pipeline.name. Expected String, given null"
      );
    }
    if (!(nameObj instanceof String)) {
      throw new ValidationException(
          String.format(
              "%s:0:0: ERROR, wrong type of value given for pipeline.name. Expected String, given %s",
              filePath,
              nameObj.getClass().getSimpleName()
          )
      );
    }

    if (pipeline.containsKey("description")) {
      Object descObj = pipeline.get("description");
      if (!(descObj instanceof String)) {
        throw new ValidationException(
            String.format(
                "%s:0:0: ERROR, wrong type of value given for pipeline.description. Expected String, given %s",
                filePath,
                descObj.getClass().getSimpleName()
            )
        );
      }
    }
  }
}
