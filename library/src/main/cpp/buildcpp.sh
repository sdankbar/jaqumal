#
# The MIT License
# Copyright © 2020 Stephen Dankbar
#
# Permission is hereby granted, free of charge, to any person obtaining a copy
# of this software and associated documentation files (the "Software"), to deal
# in the Software without restriction, including without limitation the rights
# to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
# copies of the Software, and to permit persons to whom the Software is
# furnished to do so, subject to the following conditions:
#
# The above copyright notice and this permission notice shall be included in
# all copies or substantial portions of the Software.
#
# THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
# IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
# FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
# AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
# LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
# OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
# THE SOFTWARE.
#

qmake -v || exit 1
qmake ./Jaqumal.pro -spec linux-g++ || exit 1
make qmake_all || exit 1
make -j || exit 1
cp libs/libJaqumal.so ../resources/linux-x86-64 || exit 1
# This build step runs in the compile phase, AFTER Maven's process-resources has already copied the
# (previous) library from src/main/resources into target/classes. Copy the freshly built library straight into
# target/classes too so the packaged jar picks up THIS build's library instead of the previous build's. Create the
# directory first: on a fresh clone process-resources has nothing to copy for linux-x86-64, so it does not exist yet.
mkdir -p ../../../target/classes/linux-x86-64 || exit 1
cp libs/libJaqumal.so ../../../target/classes/linux-x86-64 || exit 1
