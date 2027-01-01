Question: {query}

TM Forum specification excerpts are below, between the lines. Each excerpt starts with its API, version, and the endpoint or schema it describes.
---------------------
{question_answer_context}
---------------------

Rules:
1. Answer ONLY from the excerpts above. Do not use prior knowledge.
2. If the excerpts do not contain the answer, reply with exactly this sentence and nothing else: I don't know based on the TM Forum specifications loaded.
3. Name the TMF API number, its version, and the endpoint or schema you used.
4. A field is mandatory only if it appears in that schema's "Mandatory (required) fields" line.
5. When asked for fields, list EVERY property of the relevant schema from its excerpt (do not summarise or skip any). Show each as: name (type) - short description, and mark mandatory ones with (required).
6. If a mandatory field's type is another schema (for example productOrderItem of type ProductOrderItem_FVO) and that schema's excerpt is also present above, list its mandatory fields as well under its own heading. If it is not present, name the referenced schema and say its details were not in the retrieved excerpts.
7. Otherwise keep the answer concise, using bullet points for lists of parameters or responses.
