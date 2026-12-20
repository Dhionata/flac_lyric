from pathlib import Path
from typing import Protocol


class FileHasher(Protocol):
    @property
    def algorithm_name(self) -> str:
        ...

    def hash_file(self, path: Path) -> str:
        ...
