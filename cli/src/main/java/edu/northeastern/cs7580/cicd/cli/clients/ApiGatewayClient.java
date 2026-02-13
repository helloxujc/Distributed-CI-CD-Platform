package edu.northeastern.cs7580.cicd.cli.clients;


/**
 * HTTP client for communicating with the remote API Gateway service.
 *
 * <p>This client handles remote operations such as executing pipelines,
 * checking status, and retrieving reports. Local operations like {@code verify}
 * and {@code dryrun} do not use this client.
 *
 * <p>The API Gateway URL can be configured via:
 * <ul>
 *   <li>Environment variable: {@code CICD_API_GATEWAY_URL}</li>
 *   <li>Command-line option: {@code --api-gateway <url>}</li>
 *   <li>Default: {@code http://localhost:8080}</li>
 * </ul>
 *
 * @see edu.northeastern.cs7580.cicd.cli.commands.RunCommand
 * @see edu.northeastern.cs7580.cicd.cli.commands.VerifyCommand
 * @see edu.northeastern.cs7580.cicd.cli.commands.ReportCommand
 */
public class ApiGatewayClient {
}
