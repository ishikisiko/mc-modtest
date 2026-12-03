"""构建与游戏均使用同一纯 Java 参考实现判定是否可逐字节恢复 GZIP。"""
from contextlib import contextmanager
import os
from pathlib import Path
import subprocess
import tempfile
from zipfile import Path as ArchivePath

TOOL = Path(__file__).with_name('CityGzipTool.java')
JAR_NAME = 'jzlib-1.1.3.jar'


@contextmanager
def library(jar=None, root=None):
    if jar is not None:
        yield Path(jar)
        return
    if isinstance(root, ArchivePath):
        bundled = root / 'META-INF/jarjar' / JAR_NAME
        if bundled.is_file():
            with tempfile.TemporaryDirectory(prefix='yuanxian-jzlib-') as temp:
                path = Path(temp) / JAR_NAME
                path.write_bytes(bundled.read_bytes())
                yield path
            return
    gradle = Path(os.environ.get('GRADLE_USER_HOME', Path.home() / '.gradle'))
    location = gradle / 'caches/modules-2/files-2.1/com.jcraft/jzlib/1.1.3'
    path = next(location.glob('*/' + JAR_NAME), None)
    if path is None:
        raise FileNotFoundError('请通过 Gradle 构建，或用 --reference-deflater 指定 ' + JAR_NAME)
    yield path


def run(jar, arguments, data):
    java = Path(os.environ['JAVA_HOME']) / 'bin/java' if 'JAVA_HOME' in os.environ else 'java'
    return subprocess.run([java, '-Xmx384m', '-Xlog:os+container=off', '-cp', str(jar), str(TOOL), *arguments],
                          input=data, stdout=subprocess.PIPE, check=True).stdout


def reproducible(directory, names, limit, jar):
    if not names:
        return set()
    with library(jar) as path:
        checked = run(path, ['check', str(limit), str(directory.resolve())],
                      ('\n'.join(names) + '\n').encode('utf-8'))
    return set(names).intersection(checked.decode('utf-8').splitlines())


def portable_body(raw, limit, jar, root):
    with library(jar, root) as path:
        return run(path, ['encode', str(limit)], raw)
