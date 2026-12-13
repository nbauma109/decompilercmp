#!/bin/bash

mkdir -p lib
cd lib

echo "dl jardiff ..."
wget -O jardiff.jar https://github.com/scala/jardiff/releases/download/v1.2.0/jardiff.jar

cd ..
