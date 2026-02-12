#!/bin/bash

# API Gateway Integration Test Script
# This script tests all the routes configured in the API Gateway

set -e

GATEWAY_URL="http://localhost:8080"
GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

echo "======================================"
echo "API Gateway Integration Test"
echo "======================================"
echo ""

# Function to print test results
print_result() {
    local test_name=$1
    local result=$2

    if [ "$result" -eq 0 ]; then
        echo -e "${GREEN}✓ PASS${NC}: $test_name"
    else
        echo -e "${RED}✗ FAIL${NC}: $test_name"
    fi
}

# Test counter
TOTAL_TESTS=0
PASSED_TESTS=0

# Test 1: Check if API Gateway is running
echo -e "${YELLOW}[Test 1]${NC} Checking if API Gateway is running..."
TOTAL_TESTS=$((TOTAL_TESTS + 1))
if curl -s -f "${GATEWAY_URL}/actuator/health" > /dev/null 2>&1; then
    print_result "API Gateway health check" 0
    PASSED_TESTS=$((PASSED_TESTS + 1))
else
    print_result "API Gateway health check" 1
    echo -e "${RED}ERROR: API Gateway is not running at ${GATEWAY_URL}${NC}"
    echo "Please start the API Gateway with: ./gradlew bootRun"
    exit 1
fi
echo ""

# Test 2: Check gateway routes configuration
echo -e "${YELLOW}[Test 2]${NC} Checking gateway routes configuration..."
TOTAL_TESTS=$((TOTAL_TESTS + 1))
ROUTES_OUTPUT=$(curl -s "${GATEWAY_URL}/actuator/gateway/routes")
if echo "$ROUTES_OUTPUT" | grep -q "execution_run" && \
   echo "$ROUTES_OUTPUT" | grep -q "execution_status" && \
   echo "$ROUTES_OUTPUT" | grep -q "report_service"; then
    print_result "Gateway routes configuration" 0
    PASSED_TESTS=$((PASSED_TESTS + 1))
    echo "  Routes found: execution_run, execution_status, report_service"
else
    print_result "Gateway routes configuration" 1
fi
echo ""

# Test 3: Check application info
echo -e "${YELLOW}[Test 3]${NC} Checking application info..."
TOTAL_TESTS=$((TOTAL_TESTS + 1))
INFO_OUTPUT=$(curl -s "${GATEWAY_URL}/actuator/info")
if echo "$INFO_OUTPUT" | grep -q "CI/CD API Gateway"; then
    print_result "Application info endpoint" 0
    PASSED_TESTS=$((PASSED_TESTS + 1))
    echo "$INFO_OUTPUT" | jq '.' 2>/dev/null || echo "$INFO_OUTPUT"
else
    print_result "Application info endpoint" 1
fi
echo ""

# Test 4: Test CORS configuration
echo -e "${YELLOW}[Test 4]${NC} Testing CORS configuration..."
TOTAL_TESTS=$((TOTAL_TESTS + 1))
CORS_RESPONSE=$(curl -s -I -X OPTIONS \
    -H "Origin: http://localhost:3000" \
    -H "Access-Control-Request-Method: POST" \
    "${GATEWAY_URL}/api/run")

if echo "$CORS_RESPONSE" | grep -q "Access-Control-Allow-Origin"; then
    print_result "CORS configuration" 0
    PASSED_TESTS=$((PASSED_TESTS + 1))
else
    print_result "CORS configuration" 1
fi
echo ""

# Test 5: Test POST /api/run route (expect error if backend not running)
echo -e "${YELLOW}[Test 5]${NC} Testing POST /api/run route..."
TOTAL_TESTS=$((TOTAL_TESTS + 1))
HTTP_CODE=$(curl -s -o /dev/null -w "%{http_code}" \
    -X POST "${GATEWAY_URL}/api/run" \
    -H "Content-Type: application/json" \
    -d '{"pipelineName":"test"}')

if [ "$HTTP_CODE" = "503" ] || [ "$HTTP_CODE" = "200" ] || [ "$HTTP_CODE" = "201" ]; then
    print_result "POST /api/run route" 0
    PASSED_TESTS=$((PASSED_TESTS + 1))
    if [ "$HTTP_CODE" = "503" ]; then
        echo "  Note: Backend service not available (expected in Phase 1 without Execution Service)"
    else
        echo "  Backend service responded with HTTP $HTTP_CODE"
    fi
else
    print_result "POST /api/run route" 1
    echo "  Unexpected HTTP code: $HTTP_CODE"
fi
echo ""

# Test 6: Test GET /api/status route
echo -e "${YELLOW}[Test 6]${NC} Testing GET /api/status/{runId} route..."
TOTAL_TESTS=$((TOTAL_TESTS + 1))
HTTP_CODE=$(curl -s -o /dev/null -w "%{http_code}" \
    "${GATEWAY_URL}/api/status/1")

if [ "$HTTP_CODE" = "503" ] || [ "$HTTP_CODE" = "200" ] || [ "$HTTP_CODE" = "404" ]; then
    print_result "GET /api/status/{runId} route" 0
    PASSED_TESTS=$((PASSED_TESTS + 1))
    if [ "$HTTP_CODE" = "503" ]; then
        echo "  Note: Backend service not available (expected in Phase 1 without Execution Service)"
    else
        echo "  Backend service responded with HTTP $HTTP_CODE"
    fi
else
    print_result "GET /api/status/{runId} route" 1
    echo "  Unexpected HTTP code: $HTTP_CODE"
fi
echo ""

# Test 7: Test GET /api/report route
echo -e "${YELLOW}[Test 7]${NC} Testing GET /api/report route..."
TOTAL_TESTS=$((TOTAL_TESTS + 1))
HTTP_CODE=$(curl -s -o /dev/null -w "%{http_code}" \
    "${GATEWAY_URL}/api/report/pipeline/default")

if [ "$HTTP_CODE" = "503" ] || [ "$HTTP_CODE" = "200" ] || [ "$HTTP_CODE" = "404" ]; then
    print_result "GET /api/report route" 0
    PASSED_TESTS=$((PASSED_TESTS + 1))
    if [ "$HTTP_CODE" = "503" ]; then
        echo "  Note: Backend service not available (expected in Phase 1 without Report Service)"
    else
        echo "  Backend service responded with HTTP $HTTP_CODE"
    fi
else
    print_result "GET /api/report route" 1
    echo "  Unexpected HTTP code: $HTTP_CODE"
fi
echo ""

# Test 8: Test metrics endpoint
echo -e "${YELLOW}[Test 8]${NC} Testing metrics endpoint..."
TOTAL_TESTS=$((TOTAL_TESTS + 1))
if curl -s -f "${GATEWAY_URL}/actuator/metrics" > /dev/null 2>&1; then
    print_result "Metrics endpoint" 0
    PASSED_TESTS=$((PASSED_TESTS + 1))
else
    print_result "Metrics endpoint" 1
fi
echo ""

# Summary
echo "======================================"
echo "Test Summary"
echo "======================================"
echo -e "Total Tests: $TOTAL_TESTS"
echo -e "Passed: ${GREEN}$PASSED_TESTS${NC}"
echo -e "Failed: ${RED}$((TOTAL_TESTS - PASSED_TESTS))${NC}"
echo ""

if [ $PASSED_TESTS -eq $TOTAL_TESTS ]; then
    echo -e "${GREEN}✓ All tests passed!${NC}"
    echo ""
    echo "Next steps:"
    echo "1. Start Execution Service on port 8082"
    echo "2. Start Report Service on port 8083"
    echo "3. Test complete pipeline execution"
    exit 0
else
    echo -e "${RED}✗ Some tests failed${NC}"
    echo ""
    echo "Troubleshooting:"
    echo "1. Ensure API Gateway is running: ./gradlew bootRun"
    echo "2. Check logs for errors"
    echo "3. Verify configuration in application.yml"
    exit 1
fi