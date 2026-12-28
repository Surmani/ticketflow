# Common passwords list

`common-passwords.txt.gz` holds about 47,000 common and breached passwords with 12 or more characters,
in lower case, one per line. Shorter ones are not needed: the password policy already requires 12 characters.

Source: [SecLists](https://github.com/danielmiessler/SecLists) (MIT License, Copyright (c) 2018 Daniel Miessler):
- `Passwords/Common-Credentials/xato-net-10-million-passwords-1000000.txt`
- `Passwords/Common-Credentials/100k-most-used-passwords-NCSC.txt`

Generated with:
```bash
cat xato-net-10-million-passwords-1000000.txt 100k-most-used-passwords-NCSC.txt \
  | tr -d '\r' | LC_ALL=C grep -E '^[[:print:]]{12,128}$' | tr 'A-Z' 'a-z' | LC_ALL=C sort -u \
  | gzip -9 > common-passwords.txt.gz
```
These are publicly known leaked passwords, not secrets of this project.
