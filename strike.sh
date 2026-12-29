#!/bin/bash
# strike.sh NAME WEAPON WHEN SHOTS END [state|lone] [extra lab words]: a strike in the smoke of a mushroom saved from the game; run from the folder of the incoming checkout.
#   strike.sh d2 drone 120 121,123,126,129 129.5          Shahed-136 two minutes after the burst (game-130.state)
#   strike.sh g5 rocket 301 302,304,307,310 310.5 310     a Grad on the five-minute state (game-310.state)
#   strike.sh l1 rocket 1 2,4,7,10 10.5 lone              the same strike without a burst
# The numbers of the burst and the wind are those of the game the states come from. lag is how much later than its burst the engine's clock began.
set -e; H=$(cd "$(dirname "$0")" && pwd); N=$1; W=$2; T=$3; SHOTS=$4; END=$5; ST=${6:-130}; shift 5; shift || true; OUT=$PWD/mod/run/strike/$N; REPO=$PWD; mkdir -p $OUT; cd mod
./gradlew --daemon -q matterLabClasspath devtestClasses strikeLabClasses
if [ $ST = lone ]; then A="storm=0 burst=0 lag=0"; else [ -e $H/game-$ST.state ] || xz -dc $H/game-$ST.state.xz | gzip -1 > $H/game-$ST.state; A="storm=1 lag=${LAG:-11.617} state=$H/game-$ST.state"; fi
export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe
exec xvfb-run -a java $FLAGS -Xmx2g -Dmatter.exact=true -Dorg.apache.logging.log4j.level=INFO -cp "$(cat build/matter-lab.classpath)" ua.zentix.matter.StrikeLab mushroom $OUT kt=15.0 hob=0.0 surface=1 x=0.5 z=-4929.5 base=65.0 winddir=-2.741591 windspeed=4.621858 seed=-1327479407486044401 size=1.0 wave=1.0 visibility=20000.0 fires=1 earth=turf sea=0 eyes=0.50:71.00:70.50 light=noon $A strikes=$T/$W/0/4930 shots=$SHOTS end=$END "$@" > $OUT/log.txt 2>&1
