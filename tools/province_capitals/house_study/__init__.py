"""七州原址建筑设计。复用从 tools/ 直接导入的州城施工模块。"""

import sys
from pathlib import Path

TOOLS = Path(__file__).resolve().parents[2]
if str(TOOLS) not in sys.path:
    sys.path.insert(0, str(TOOLS))
