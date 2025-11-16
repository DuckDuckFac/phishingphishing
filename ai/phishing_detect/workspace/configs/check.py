import yaml
import sys
import platform
import subprocess
import pkg_resources

def get_installed_packages():
    packages = {pkg.key: pkg.version for pkg in pkg_resources.working_set}
    return packages

def get_python_env_info():
    env_info = {
        "python_version": sys.version,
        "platform": platform.platform(),
        "processor": platform.processor(),
        "python_implementation": platform.python_implementation(),
        "installed_packages": get_installed_packages()
    }
    return env_info

# 환경정보 수집
env_config = get_python_env_info()

# YAML에 저장
with open("current_env_config.yml", "w", encoding="utf-8") as file:
    yaml.dump(env_config, file, allow_unicode=True)

print("현재 환경설정이 current_env_config.yml에 저장되었습니다.")
