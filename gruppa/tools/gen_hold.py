from orch_models import *
MODELS = {"violin": [lambda a: fiddle(a, "honey", "walnut")], "cello": [lambda a: fiddle(a, "cherry", "rosewood", 2.0, 8.0, False)], "contrabass": [lambda a: fiddle(a, "walnut", "rosewood", 2.3, 5.0, False)], "flute": [flute], "oboe": [lambda a: reed(a, "oboe")], "clarinet": [lambda a: reed(a, "clarinet")],
          "bassoon": [bassoon], "sax": [sax], "trumpet": [trumpet], "trombone": [lambda a: trombone(a, "body"), lambda a: trombone(a, "slide")], "horn": [horn], "tuba": [tuba]}
