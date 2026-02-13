module edu.northeastern.cs7580.cicd.cli {
  // Require the pipeline library
  requires edu.northeastern.cs7580.cicd.pipelinelib;

  // Other dependencies
  requires info.picocli;
  requires org.slf4j;
  requires java.base;
  requires lombok;

  // Export CLI packages if needed
  exports edu.northeastern.cs7580.cicd.cli;
  exports edu.northeastern.cs7580.cicd.cli.commands;
}