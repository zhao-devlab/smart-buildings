@echo off
chcp 936 >nul
setlocal
set "ENV_DIR=D:\Dev\Python\Envs\airecognize"
set "CONDA=D:\Dev\Python\Anaconda3\Scripts\conda.exe"
set "PY=%ENV_DIR%\python.exe"
set "MODELSCOPE_CACHE=D:\Dev\Cache\ModelsScope"

if not exist "%CONDA%" (
  echo [ERROR] 未找到 conda：%CONDA%
  pause
  exit /b 1
)

if not exist "%PY%" (
  echo [1/6] 创建 Python 3.10 环境：%ENV_DIR%
  "%CONDA%" create -p "%ENV_DIR%" python=3.10 pip -y || goto :error
) else (
  echo [1/6] 环境已存在：%ENV_DIR%
)

echo [2/6] 安装核心框架（TensorFlow / Flask / OpenCV / pandas / scikit-learn）...
"%PY%" -m pip install --proxy "" --no-input flask==2.0.1 werkzeug==2.0.3 numpy==1.23.5 opencv-python==4.8.0.76 pandas==1.5.3 Pillow==9.5.0 tensorflow==2.10.0 scikit-learn==1.6.1 pyarrow==12.0.1 dill==0.3.6 || goto :error

echo [3/6] 安装 PyTorch / Ultralytics ...
"%PY%" -m pip install --proxy "" --no-input torch==2.0.1 torchvision==0.15.2 ultralytics==8.0.196 || goto :error

echo [4/6] 安装 ModelScope / timm / waitress ...
"%PY%" -m pip install --proxy "" --no-input modelscope==1.4.2 timm==0.6.12 easydict==1.10 waitress==3.0.2 || goto :error


echo [5/6] 安装 mmcv-full 1.7.2 / mmdet（Windows CPU 轮子）...
"%PY%" -m pip install --proxy "" --no-input setuptools==80.10.2 || goto :error
"%PY%" -m pip install --proxy "" --no-input mmcv-full==1.7.2 -f https://download.openmmlab.com/mmcv/dist/cpu/torch2.0/index.html || goto :error
"%PY%" -m pip install --proxy "" --no-input mmdet==2.28.2 || goto :error

echo [6/6] 验证依赖 ...
"%PY%" -c "import tensorflow, torch, modelscope, mmcv, mmdet, ultralytics; print('AI dependencies OK')" || goto :error
if not exist "%MODELSCOPE_CACHE%" mkdir "%MODELSCOPE_CACHE%"

echo.
echo AI 环境配置完成：%PY%
pause
exit /b 0

:error
echo.
echo 安装失败，请查看上方日志。
pause
exit /b 1
