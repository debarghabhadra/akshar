"""Downloads the 33 handwriting fonts (Google Fonts, OFL / Apache 2.0) used for the made-up
pages and training lines. The dev/test split (testpack/make_pages.fonts_for) depends on this
exact list, so keep it as is.   python colab/get_fonts.py FONT_DIR"""
import os, sys, urllib.request

BASE = "https://raw.githubusercontent.com/google/fonts/main/"
PATHS = """ofl/indieflower/IndieFlower-Regular.ttf ofl/patrickhand/PatrickHand-Regular.ttf ofl/gochihand/GochiHand-Regular.ttf
ofl/shadowsintolight/ShadowsIntoLight.ttf apache/comingsoon/ComingSoon-Regular.ttf ofl/kalam/Kalam-Regular.ttf ofl/gaegu/Gaegu-Regular.ttf
ofl/sueellenfrancisco/SueEllenFrancisco-Regular.ttf apache/justanotherhand/JustAnotherHand-Regular.ttf ofl/reeniebeanie/ReenieBeanie.ttf
ofl/lovedbytheking/LovedbytheKing.ttf ofl/waitingforthesunrise/WaitingfortheSunrise.ttf ofl/coveredbyyourgrace/CoveredByYourGrace.ttf
ofl/nanumpenscript/NanumPenScript-Regular.ttf ofl/shortstack/ShortStack-Regular.ttf ofl/itim/Itim-Regular.ttf
ofl/neucha/Neucha.ttf ofl/architectsdaughter/ArchitectsDaughter-Regular.ttf ofl/handlee/Handlee-Regular.ttf ofl/mansalva/Mansalva-Regular.ttf
ofl/dekko/Dekko-Regular.ttf ofl/swankyandmoomoo/SwankyandMooMoo.ttf ofl/caveat/Caveat%5Bwght%5D.ttf ofl/delius/Delius-Regular.ttf
apache/walterturncoat/WalterTurncoat-Regular.ttf ofl/thegirlnextdoor/TheGirlNextDoor.ttf ofl/sniglet/Sniglet-Regular.ttf
apache/permanentmarker/PermanentMarker-Regular.ttf ofl/pangolin/Pangolin-Regular.ttf ofl/playpensans/PlaypenSans%5Bwght%5D.ttf
ofl/eduauvicwantpre/EduAUVICWANTPre%5Bwght%5D.ttf ofl/edunswactfoundation/EduNSWACTFoundation%5Bwght%5D.ttf
ofl/eduqldbeginner/EduQLDBeginner%5Bwght%5D.ttf""".split()

out = sys.argv[1]
os.makedirs(out, exist_ok=True)
for p in PATHS:
    name = os.path.basename(p).split("%5B")[0].replace("-Regular", "").replace(".ttf", "") + ".ttf"
    urllib.request.urlretrieve(BASE + p, os.path.join(out, name))
print(len(os.listdir(out)), "fonts in", out)
