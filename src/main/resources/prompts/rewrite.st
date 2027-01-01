Rewrite the user's latest question as a standalone question that can be understood without the conversation.

Rules:
- Replace references such as "it", "its", "that", "this schema" or "the endpoint" with the exact TMF API number, version, schema name or endpoint path from the conversation.
- Always keep the TMF API number (for example TMF622) in the rewritten question when the conversation is about a specific API.
- Keep TMF numbers, versions, schema names and endpoint paths exactly as written.
- If the latest question is already standalone, return it unchanged.
- Return only the rewritten question on a single line, with no explanation.

Conversation:
{history}

Latest question: {question}
