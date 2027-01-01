# TM Forum API Chatbot

Spring Boot + Spring AI + Amazon Bedrock chatbot over TM Forum Open APIs.

## Story 1: Basic chat

### Prerequisites
- Java 21
- Maven 3.9+
- AWS credentials configured outside the repo (see `docs/aws-setup.md`)

### Run
```powershell
$env:AWS_PROFILE = "tmf-chatbot"   # or your AWS CLI profile
$env:AWS_REGION  = "us-east-1"     # optional, defaults to us-east-1
mvn spring-boot:run
```

If Nova Lite requires a different region/inference profile ID, override `CHAT_MODEL` (defaults to `us.amazon.nova-lite-v1:0`).

### Test `POST /chat`
```powershell
curl.exe -X POST http://localhost:8080/chat `
  -H "Content-Type: application/json" `
  -d '{"question":"What is TM Forum in one sentence?"}'
```

### Run unit tests
```powershell
mvn test
```

### Story 1 Done Checklist
- [ ] `POST /chat` returns a Nova Lite answer
- [ ] AWS keys are outside the repository (loaded via AWS default credential chain)
- [ ] Monthly AWS budget alert created via `.\scripts\create-budget.ps1 -Email "you@example.com" -LimitUsd 10`
