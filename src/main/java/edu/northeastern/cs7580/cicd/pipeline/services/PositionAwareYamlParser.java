package edu.northeastern.cs7580.cicd.pipeline.services;

import lombok.Getter;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.composer.Composer;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;
import org.yaml.snakeyaml.nodes.Tag;
import org.yaml.snakeyaml.parser.Parser;
import org.yaml.snakeyaml.parser.ParserImpl;
import org.yaml.snakeyaml.reader.StreamReader;
import org.yaml.snakeyaml.resolver.Resolver;
import org.yaml.snakeyaml.scanner.Scanner;
import org.yaml.snakeyaml.scanner.ScannerImpl;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parses YAML files while preserving line and column position information.
 *
 * <p>This parser uses SnakeYAML's low-level Composer API to extract position
 * data for each YAML node, enabling precise error reporting.
 */
public class PositionAwareYamlParser {

  @Getter
  private final Map<String, Position> keyPositions = new HashMap<>();

  @Getter
  private final Map<String, Position> valuePositions = new HashMap<>();

  @Getter
  private final Map<String, String> valueTypes = new HashMap<>();

  /**
   * Represents a position in the YAML file.
   */
  @Getter
  public static class Position {
    private final int line;
    private final int column;

    public Position(int line, int column) {
      this.line = line;
      this.column = column;
    }
  }

  /**
   * Parses a YAML file and returns the data with position tracking.
   *
   * @param filePath path to the YAML file
   * @return parsed YAML data as a Map
   * @throws IOException if file cannot be read
   */
  public Map<String, Object> parse(Path filePath) throws IOException {
    try (FileInputStream fis = new FileInputStream(filePath.toFile())) {
      StreamReader reader = new StreamReader(new InputStreamReader(fis, StandardCharsets.UTF_8));
      LoaderOptions loaderOptions = new LoaderOptions();
      Scanner scanner = new ScannerImpl(reader, loaderOptions);
      Parser parser = new ParserImpl(scanner);
      Composer composer = new Composer(parser, new Resolver(), loaderOptions);


      Node rootNode = composer.getSingleNode();

      if (rootNode == null) {
        return new HashMap<>();
      }

      if (!(rootNode instanceof MappingNode)) {
        return new HashMap<>();
      }

      return parseMapping((MappingNode) rootNode, "");
    }
  }

  /**
   * Recursively parses a mapping node and tracks positions.
   */
  private Map<String, Object> parseMapping(MappingNode mappingNode, String prefix) {
    Map<String, Object> result = new LinkedHashMap<>();

    for (NodeTuple tuple : mappingNode.getValue()) {
      Node keyNode = tuple.getKeyNode();
      Node valueNode = tuple.getValueNode();

      if (!(keyNode instanceof ScalarNode)) {
        continue;
      }

      String key = ((ScalarNode) keyNode).getValue();
      String fullPath = prefix.isEmpty() ? key : prefix + "." + key;

      // Store key position
      keyPositions.put(fullPath, new Position(
          keyNode.getStartMark().getLine() + 1,
          keyNode.getStartMark().getColumn() + 1
      ));

      // Store value position
      valuePositions.put(fullPath, new Position(
          valueNode.getStartMark().getLine() + 1,
          valueNode.getStartMark().getColumn() + 1
      ));

      // Store the actual YAML type
      String yamlType = getYamlType(valueNode);
      valueTypes.put(fullPath, yamlType);

      // Parse the value
      Object value = parseNode(valueNode, fullPath);
      result.put(key, value);
    }

    return result;
  }

  /**
   * Parses a node and returns its value.
   */
  private Object parseNode(Node node, String path) {
    if (node instanceof ScalarNode) {
      return ((ScalarNode) node).getValue();
    } else if (node instanceof SequenceNode) {
      return parseSequence((SequenceNode) node, path);
    } else if (node instanceof MappingNode) {
      return parseMapping((MappingNode) node, path);
    }
    return null;
  }

  /**
   * Parses a sequence (list) node.
   */
  private List<Object> parseSequence(SequenceNode sequenceNode, String path) {
    List<Object> result = new ArrayList<>();
    int index = 0;

    for (Node itemNode : sequenceNode.getValue()) {
      String indexPath = path + "[" + index + "]";

      // Store position for list items
      valuePositions.put(indexPath, new Position(
          itemNode.getStartMark().getLine() + 1,
          itemNode.getStartMark().getColumn() + 1
      ));

      String yamlType = getYamlType(itemNode);
      valueTypes.put(indexPath, yamlType);

      result.add(parseNode(itemNode, indexPath));
      index++;
    }

    return result;
  }

  /**
   * Gets the position of a key in the YAML file.
   *
   * @param path dot-separated path to the key (e.g., "pipeline.name")
   * @return Position or null if not found
   */
  public Position getKeyPosition(String path) {
    return keyPositions.get(path);
  }

  /**
   * Gets the position of a value in the YAML file.
   *
   * @param path dot-separated path to the value
   * @return Position or null if not found
   */
  public Position getValuePosition(String path) {
    return valuePositions.get(path);
  }

  /**
   * Determines the actual YAML type from the node's tag.
   *
   * @param node the YAML node
   * @return the YAML type as a string
   */
  private String getYamlType(Node node) {
    if (node instanceof ScalarNode) {
      ScalarNode scalarNode = (ScalarNode) node;
      Tag tag = scalarNode.getTag();

      // Check the tag to determine actual type
      if (tag.equals(Tag.STR)) {
        return "string";
      } else if (tag.equals(Tag.INT)) {
        return "integer";
      } else if (tag.equals(Tag.FLOAT)) {
        return "float";
      } else if (tag.equals(Tag.BOOL)) {
        return "boolean";
      } else if (tag.equals(Tag.NULL)) {
        return "null";
      } else {
        return "string"; // Default to string for unknown scalar types
      }
    } else if (node instanceof SequenceNode) {
      return "list";
    } else if (node instanceof MappingNode) {
      return "map";
    }
    return "unknown";
  }

  /**
   * Gets the YAML type of a value at the given path.
   *
   * @param path dot-separated path to the value
   * @return the YAML type as a string, or null if not found
   */
  public String getValueType(String path) {
    return valueTypes.get(path);
  }
}