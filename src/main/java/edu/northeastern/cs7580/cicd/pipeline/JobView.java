package edu.northeastern.cs7580.cicd.pipeline;

/**
 * Minimal view of a job definition required for {@code needs} validation.
 *
 * <p>This interface decouples the validator from the YAML parser and any internal model classes.
 * Implementations may wrap parsed YAML structures or domain model objects.
 *
 * <p>Contract:
 * <ul>
 *   <li>{@link #name()} must be unique across the pipeline.</li>
 *   <li>{@link #stage()} must be non-null.</li>
 *   <li>{@link #needs()} returns {@code null} if the {@code needs} key was not present in YAML.
 *   </li>
 *   <li>{@link #needs()} returns an empty list if YAML contained {@code needs: []}.</li>
 * </ul>
 */
public interface JobView {

  String name();

  String stage();

  java.util.List<String> needs(); //if no needs, this is null

}
