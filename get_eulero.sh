#!/bin/bash

git clone https://github.com/oris-tool/eulero_2.0.git

cd eulero_2.0/eulero

mvn install

cd ../../
 
rm -rf eulero_2.0
