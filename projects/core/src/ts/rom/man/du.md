Counts the way drives do: a file takes its size but at least 500 bytes, a directory 500 bytes. Other drives below a
path (the ROM and disks below `/`) are counted too; with `-x` they are not, and `du -x` of a drive's mount point is what
`df` shows as used. The devices in `/dev` take no space. `-b` adds up the sizes of the files instead and prints bytes.
