# unrar5j decoders

Part of [unrar5j](https://github.com/RealBurst/unrar5j) 3.0.1 by Stephane Bury, under the Apache License 2.0
(see `LICENSE` and `NOTICE`). KaiHatch reads the RAR headers itself and uses only the decoders, so the
archive readers, the command line tool and the RAR5 encryption code are left out.

Changes from 3.0.1, also noted at the top of each changed file:

- `Rar4Unpacker`: accepts compression tables with unused codes, end-of-file markers shorter than a byte,
  and empty files in solid archives.
- `Rar5Unpacker`: accepts empty files in solid archives.
- `Rar4Crypto`: passwords in any script and over 28 characters, a faster key setup, and it returns the key
  instead of a cipher.

Before updating, check whether a newer release already has these fixes.
