***

# 📁 프로젝트 구조

```
ai/
└── phishing_detect/
    ├── configs/         # 환경설정, 모델/학습 config 파일 (yaml, json 등)
    ├── data/            # 데이터셋/전처리데이터/샘플데이터
    ├── models/          # 저장된 모델파일(.pt, .onnx 등), 가중치, 체크포인트
    ├── notebooks/       # 분석/실험용 Jupyter 노트북
    ├── scripts/         # 학습, 추론 등 각종 실행 스크립트(train.py, infer.py 등)
    └── src/             # 주요 소스코드, 모델/데이터처리/서빙 등 모듈구현
```

***

## 📑 각 폴더 목적

- **configs/**  
  환경설정, 모델 및 학습 관련 파라미터 파일 저장(yaml/json 등).

- **data/**  
  데이터셋(raw, processed), 증강 및 분류 샘플 등 데이터 관련 파일.

- **models/**  
  학습·추론에 쓰이는 모델 파일, 체크포인트, 최적/배포 모델(.pt, .onnx 등).

- **notebooks/**  
  Jupyter, Colab 등 노트북 파일로 데이터 분석, 실험 기록, 튜닝 등 활용.

- **scripts/**  
  WORKFLOW 실행용 스크립트(학습: train.py, 예측: infer.py, 배포 등).

- **src/**  
  실제 파이썬/모듈 소스, 모델 아키텍처, 데이터 처리, 서빙 소스 등이 포함.

***