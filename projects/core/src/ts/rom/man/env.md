Environment variables are shared by the programs of a computer; those given to `env` (or as `NAME=value program` in
bash) belong to that program and the programs it starts. So `env` cannot start a program with fewer variables.
