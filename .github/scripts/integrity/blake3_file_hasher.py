from pathlib import Path


class Blake3FileHasher:
    CHUNK_SIZE: int = 1024 * 1024  # 1 MiB streaming buffer

    @property
    def algorithm_name(self) -> str:
        return 'BLAKE3'

    def hash_file(self, path: Path) -> str:
        try:
            from blake3 import blake3
        except ImportError as exc:
            raise RuntimeError(
                'Pacote `blake3` não instalado. Execute `pip install blake3` antes de gerar hashes BLAKE3.'
            ) from exc

        hasher = blake3(max_threads=blake3.AUTO)
        buffer = bytearray(self.CHUNK_SIZE)
        view = memoryview(buffer)

        with path.open('rb') as stream:
            while True:
                bytes_read = stream.readinto(buffer)
                if not bytes_read:
                    break
                hasher.update(view[:bytes_read])

        return hasher.hexdigest()
