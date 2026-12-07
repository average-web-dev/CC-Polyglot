## Examples

    find /home -name "*.js" -newer /home/last
    find . -type d -name node_modules -prune -o -name "*.ts" -print
    find . -type f -exec wc -l {} +

Quote patterns, or bash expands them before `find` sees them. `-delete` works from the bottom up (so `-prune` has no
effect with it). `-size n` without a unit counts blocks of 512 bytes.
