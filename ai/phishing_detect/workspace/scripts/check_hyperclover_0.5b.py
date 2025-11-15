from transformers import AutoConfig

config = AutoConfig.from_pretrained("naver-hyperclovax/HyperCLOVAX-SEED-Text-Instruct-0.5B")
print("num_heads:", config.num_attention_heads)
print("hidden_size:", config.hidden_size)
print("num_layers:", config.num_hidden_layers)
