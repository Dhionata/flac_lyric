from dataclasses import dataclass


@dataclass(frozen=True, slots=True)
class ArtifactDigest:
    filename: str
    size_bytes: int
    digest_hex: str

    @property
    def formatted_size(self) -> str:
        return self.format_size(self.size_bytes)

    @staticmethod
    def format_size(size_bytes: int) -> str:
        if size_bytes < 0:
            raise ValueError('size_bytes não pode ser negativo.')
        if size_bytes < 1024:
            return f'{size_bytes} B'
        if size_bytes < 1024 * 1024:
            return f'{size_bytes / 1024:.1f} KB'
        if size_bytes < 1024 * 1024 * 1024:
            return f'{size_bytes / (1024 * 1024):.2f} MB'
        return f'{size_bytes / (1024 * 1024 * 1024):.2f} GB'
