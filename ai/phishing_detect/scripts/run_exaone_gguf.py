from llama_cpp import Llama

llm = Llama(
    model_path=r'C:\Users\SSAFY\Desktop\project\S13P31B104\ai\phishing_detect\scripts\exaone_4.0_1.2b\EXAONE-4.0-1.2B-Q4_K_M.gguf',
    n_ctx=512,
)

response = llm("Hello, how are you?", max_tokens=256)
print(response['choices'][0]['text'])
